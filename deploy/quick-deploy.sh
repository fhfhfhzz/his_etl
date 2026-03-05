#!/bin/bash
###############################################################################
# Medical ETL System - Quick Deployment Script
# 
# This script provides a one-command deployment for the Medical ETL system.
# It supports both development and production environments.
#
# Usage:
#   ./quick-deploy.sh [dev|prod] [options]
#
# Options:
#   --skip-middleware    Skip middleware deployment (use existing)
#   --skip-build         Skip application build
#   --dry-run            Show what would be deployed without actually deploying
#
# Examples:
#   ./quick-deploy.sh dev
#   ./quick-deploy.sh prod --skip-middleware
###############################################################################

set -e

# Color output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m' # No Color

# Configuration
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_ROOT="$(cd "$SCRIPT_DIR/.." && pwd)"
ENV="${1:-dev}"
SKIP_MIDDLEWARE=false
SKIP_BUILD=false
DRY_RUN=false

# Parse arguments
shift || true
while [[ $# -gt 0 ]]; do
    case $1 in
        --skip-middleware)
            SKIP_MIDDLEWARE=true
            shift
            ;;
        --skip-build)
            SKIP_BUILD=true
            shift
            ;;
        --dry-run)
            DRY_RUN=true
            shift
            ;;
        *)
            echo -e "${RED}Unknown option: $1${NC}"
            exit 1
            ;;
    esac
done

# Functions
log_info() {
    echo -e "${GREEN}[INFO]${NC} $1"
}

log_warn() {
    echo -e "${YELLOW}[WARN]${NC} $1"
}

log_error() {
    echo -e "${RED}[ERROR]${NC} $1"
}

check_prerequisites() {
    log_info "Checking prerequisites..."
    
    # Check Docker
    if ! command -v docker &> /dev/null; then
        log_error "Docker is not installed. Please install Docker first."
        exit 1
    fi
    
    # Check Docker Compose
    if ! command -v docker-compose &> /dev/null; then
        log_error "Docker Compose is not installed. Please install Docker Compose first."
        exit 1
    fi
    
    # Check Maven (if not skipping build)
    if [ "$SKIP_BUILD" = false ]; then
        if ! command -v mvn &> /dev/null; then
            log_error "Maven is not installed. Please install Maven or use --skip-build."
            exit 1
        fi
    fi
    
    log_info "All prerequisites satisfied."
}

deploy_middleware() {
    if [ "$SKIP_MIDDLEWARE" = true ]; then
        log_warn "Skipping middleware deployment."
        return
    fi
    
    log_info "Deploying middleware services..."
    
    cd "$PROJECT_ROOT"
    
    if [ "$DRY_RUN" = true ]; then
        log_info "[DRY RUN] Would execute: docker-compose up -d"
        return
    fi
    
    docker-compose up -d
    
    log_info "Waiting for middleware services to be ready..."
    sleep 30
    
    # Check PostgreSQL
    docker-compose exec -T postgres pg_isready -U postgres || {
        log_error "PostgreSQL is not ready"
        exit 1
    }
    
    # Check Redis
    docker-compose exec -T redis redis-cli ping || {
        log_error "Redis is not ready"
        exit 1
    }
    
    log_info "Middleware services are ready."
}

build_application() {
    if [ "$SKIP_BUILD" = true ]; then
        log_warn "Skipping application build."
        return
    fi
    
    log_info "Building application..."
    
    cd "$PROJECT_ROOT"
    
    if [ "$DRY_RUN" = true ]; then
        log_info "[DRY RUN] Would execute: mvn clean package -DskipTests"
        return
    fi
    
    mvn clean package -DskipTests
    
    if [ ! -f "target/his-etl-system-1.0.0-SNAPSHOT.jar" ]; then
        log_error "Build failed: JAR file not found"
        exit 1
    fi
    
    log_info "Application built successfully."
}

deploy_application() {
    log_info "Deploying application..."
    
    cd "$PROJECT_ROOT"
    
    if [ "$DRY_RUN" = true ]; then
        log_info "[DRY RUN] Would start application with profile: $ENV"
        return
    fi
    
    # Stop existing application if running
    if [ -f "application.pid" ]; then
        log_info "Stopping existing application..."
        kill $(cat application.pid) 2>/dev/null || true
        rm application.pid
    fi
    
    # Start application
    log_info "Starting application with profile: $ENV"
    nohup java -jar \
        -Dspring.profiles.active="$ENV" \
        -Xms2g -Xmx4g \
        target/his-etl-system-1.0.0-SNAPSHOT.jar \
        > logs/application.log 2>&1 &
    
    echo $! > application.pid
    
    log_info "Waiting for application to start..."
    
    # Wait for health check
    for i in {1..30}; do
        if curl -sf http://localhost:8080/api/etl/health > /dev/null 2>&1; then
            log_info "Application started successfully!"
            return
        fi
        sleep 5
    done
    
    log_error "Application failed to start. Check logs/application.log for details."
    exit 1
}

show_status() {
    log_info "Deployment Status:"
    echo ""
    echo "Middleware Services:"
    docker-compose ps
    echo ""
    echo "Application:"
    if [ -f "application.pid" ] && kill -0 $(cat application.pid) 2>/dev/null; then
        echo -e "  Status: ${GREEN}RUNNING${NC}"
        echo "  PID: $(cat application.pid)"
        echo "  Health: http://localhost:8080/api/etl/health"
    else
        echo -e "  Status: ${RED}STOPPED${NC}"
    fi
}

# Main execution
main() {
    log_info "Starting Medical ETL System deployment..."
    log_info "Environment: $ENV"
    log_info "Options: SKIP_MIDDLEWARE=$SKIP_MIDDLEWARE, SKIP_BUILD=$SKIP_BUILD, DRY_RUN=$DRY_RUN"
    echo ""
    
    check_prerequisites
    deploy_middleware
    build_application
    deploy_application
    
    echo ""
    show_status
    echo ""
    log_info "Deployment completed successfully!"
    log_info "Access the application at: http://localhost:8080/api"
}

# Run main function
main
