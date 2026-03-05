#!/bin/bash
###############################################################################
# Medical ETL System - Environment Variables Configuration Example
# 
# This file demonstrates how to use environment variables to override
# configuration at runtime (Layer 4 - Highest Priority).
#
# Usage:
#   1. Copy this file: cp env-example.sh env.sh
#   2. Fill in your actual values in env.sh
#   3. Source it before starting the application: source env.sh
#   4. Start the application: ./deploy/quick-deploy.sh prod
#
# Security Note:
#   - NEVER commit env.sh to version control
#   - Add env.sh to .gitignore
#   - Use secret management tools (like HashiCorp Vault) in production
###############################################################################

# =============================================================================
# Database Configuration
# =============================================================================
export DB_URL="jdbc:postgresql://prod-db-host:5432/medical_etl_prod"
export DB_USERNAME="postgres"
export DB_PASSWORD="your-secure-database-password"
export DB_POOL_MAX_SIZE="50"
export DB_POOL_MIN_IDLE="10"

# =============================================================================
# Redis Configuration
# =============================================================================
export REDIS_HOST="prod-redis-host"
export REDIS_PORT="6379"
export REDIS_PASSWORD="your-secure-redis-password"

# =============================================================================
# Kafka Configuration
# =============================================================================
export KAFKA_BOOTSTRAP_SERVERS="prod-kafka-1:9092,prod-kafka-2:9092,prod-kafka-3:9092"

# =============================================================================
# Neo4j Configuration
# =============================================================================
export NEO4J_URI="bolt://prod-neo4j-host:7687"
export NEO4J_USERNAME="neo4j"
export NEO4J_PASSWORD="your-secure-neo4j-password"

# =============================================================================
# ETL Configuration
# =============================================================================
export CDC_DATABASE_LIST="his_prod_db"
export CDC_TABLE_LIST="patient,diagnosis,treatment,prescription,lab_result"
export CDC_SNAPSHOT_MODE="schema_only"
export CDC_PARALLEL_THREADS="8"

export DEIDENTIFICATION_LEVEL="standard"
export DEIDENTIFICATION_SALT="your-secure-salt-value"

export CHUNKING_MAX_SIZE="512"

export LOAD_BATCH_SIZE="1000"
export LOAD_PARALLEL_WRITERS="4"

# =============================================================================
# AI Agent Configuration
# =============================================================================
export LLM_PROVIDER="openai"
export LLM_MODEL="gpt-4"
export OPENAI_API_KEY="sk-your-openai-api-key"

# =============================================================================
# Tenant-Specific Configuration (Optional)
# =============================================================================
# If deploying for a specific tenant, set these variables
# export HOSPITAL_001_DEIDENTIFICATION_SALT="hospital-001-specific-salt"
# export HOSPITAL_001_NEO4J_PASSWORD="hospital-001-neo4j-password"
# export HOSPITAL_001_LLM_API_KEY="hospital-001-llm-api-key"

# =============================================================================
# Runtime Tuning (Optional)
# =============================================================================
# Override specific parameters for runtime tuning
# export MEDICAL_ETL_LOAD_BATCH-SIZE="2000"
# export MEDICAL_AI_AGENT_LLM_TEMPERATURE="0.1"

echo "✅ Environment variables loaded successfully!"
echo "   Database: $DB_URL"
echo "   Redis: $REDIS_HOST:$REDIS_PORT"
echo "   Kafka: $KAFKA_BOOTSTRAP_SERVERS"
echo "   Neo4j: $NEO4J_URI"
echo "   LLM Provider: $LLM_PROVIDER ($LLM_MODEL)"
