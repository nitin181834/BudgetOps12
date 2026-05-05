#!/bin/bash

# AWS Cost Optimization Engine - Quick Start Script

echo "╔═══════════════════════════════════════════════════════════╗"
echo "║                                                           ║"
echo "║     AWS Cost Optimization Engine - Starting...           ║"
echo "║                                                           ║"
echo "╚═══════════════════════════════════════════════════════════╝"
echo ""

# Set Java 17 (if available)
if [ -d "/Users/nitinjangir/Library/Java/JavaVirtualMachines/corretto-17.0.9/Contents/Home" ]; then
    export JAVA_HOME=/Users/nitinjangir/Library/Java/JavaVirtualMachines/corretto-17.0.9/Contents/Home
    export PATH=$JAVA_HOME/bin:$PATH
fi

# Check Java version
echo "Checking Java version..."
java_version=$(java -version 2>&1 | awk -F '"' '/version/ {print $2}' | cut -d'.' -f1)

if [ "$java_version" -lt 17 ]; then
    echo "❌ Error: Java 17 or later is required"
    echo "   Current version: $java_version"
    echo "   Please set JAVA_HOME to Java 17 or later"
    exit 1
fi

echo "✓ Java version: $java_version"
echo ""

# Check AWS credentials
echo "Checking AWS credentials..."
if [ -n "$AWS_ACCESS_KEY_ID" ] || [ -f "$HOME/.aws/credentials" ]; then
    echo "✓ AWS credentials: Found"
else
    echo "⚠ Warning: AWS credentials not configured"
    echo "  The application will work in demo mode with limited functionality."
    echo "  To enable full AWS integration:"
    echo "  1. Set environment variables: AWS_ACCESS_KEY_ID, AWS_SECRET_ACCESS_KEY"
    echo "  2. Configure ~/.aws/credentials file"
    echo "  3. Use EC2 instance profile or ECS task role"
fi
echo ""

# Build if needed
if [ ! -f "target/aws-cost-optimizer-1.0.0-SNAPSHOT.jar" ]; then
    echo "Building the project..."
    mvn clean package -DskipTests

    if [ $? -ne 0 ]; then
        echo "❌ Build failed"
        exit 1
    fi
    echo "✓ Build successful"
    echo ""
fi

# Start the application
echo "Starting AWS Cost Optimization Engine..."
echo ""

java -jar target/aws-cost-optimizer-1.0.0-SNAPSHOT.jar

