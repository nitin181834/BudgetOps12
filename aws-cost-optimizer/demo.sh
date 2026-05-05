#!/bin/bash

# AWS Cost Optimization Engine - Demo Script
# This script demonstrates the key features of the application

BASE_URL="http://localhost:8080"

echo "╔═══════════════════════════════════════════════════════════╗"
echo "║                                                           ║"
echo "║     AWS Cost Optimization Engine - DEMO                  ║"
echo "║                                                           ║"
echo "╚═══════════════════════════════════════════════════════════╝"
echo ""

# Function to pretty print JSON
print_json() {
    if command -v jq &> /dev/null; then
        echo "$1" | jq .
    else
        echo "$1"
    fi
}

# Function to wait for user
wait_for_user() {
    echo ""
    read -p "Press Enter to continue..."
    echo ""
}

# 1. Health Check
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo "1. Health Check"
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo ""
echo "Checking if the service is running..."
response=$(curl -s $BASE_URL/api/resources/health)
print_json "$response"
wait_for_user

# 2. Analyze Resources
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo "2. Analyze AWS Resources"
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo ""
echo "Analyzing all AWS resources (EC2, RDS, EBS, S3, DynamoDB)..."
response=$(curl -s $BASE_URL/api/resources/analyze)

# Extract summary
if command -v jq &> /dev/null; then
    total=$(echo "$response" | jq -r '.totalResources')
    cost=$(echo "$response" | jq -r '.summary.totalMonthlyCost')
    idle=$(echo "$response" | jq -r '.summary.idleResources')
    underutilized=$(echo "$response" | jq -r '.summary.underutilizedResources')

    echo ""
    echo "📊 Analysis Summary:"
    echo "   Total Resources: $total"
    echo "   Monthly Cost: \$$cost"
    echo "   Idle Resources: $idle"
    echo "   Underutilized: $underutilized"
else
    print_json "$response"
fi
wait_for_user

# 3. Get Recommendations
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo "3. Generate Cost Optimization Recommendations"
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo ""
echo "Generating intelligent recommendations with confidence scores..."
response=$(curl -s $BASE_URL/api/recommendations)

if command -v jq &> /dev/null; then
    total_rec=$(echo "$response" | jq -r '.totalRecommendations')
    monthly_savings=$(echo "$response" | jq -r '.summary.totalMonthlySavings')
    annual_savings=$(echo "$response" | jq -r '.summary.totalAnnualSavings')
    avg_confidence=$(echo "$response" | jq -r '.summary.averageConfidence')

    echo ""
    echo "💡 Recommendations Summary:"
    echo "   Total Recommendations: $total_rec"
    echo "   Monthly Savings: \$$monthly_savings"
    echo "   Annual Savings: \$$annual_savings"
    echo "   Average Confidence: $avg_confidence%"
    echo ""
    echo "Top Recommendations:"
    echo "$response" | jq -r '.recommendations[:3] | .[] | "   • \(.title) - Save $\(.monthlySavings)/month (Confidence: \(.confidenceScore.overallScore)%)"'
else
    print_json "$response"
fi
wait_for_user

# 4. Quick Wins
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo "4. Get Quick Wins (Low Complexity, High Savings)"
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo ""
echo "Finding easy optimization opportunities..."
response=$(curl -s $BASE_URL/api/recommendations/quick-wins)

if command -v jq &> /dev/null; then
    count=$(echo "$response" | jq -r '. | length')
    echo ""
    echo "🚀 Quick Wins Found: $count"
    echo "$response" | jq -r '.[] | "   • \(.title) - $\(.monthlySavings)/month"'
else
    print_json "$response"
fi
wait_for_user

# 5. What-If Simulation
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo "5. What-If Scenario Simulation"
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo ""
echo "Simulating the impact of applying recommendations..."
echo "(Note: This requires a POST request with resources and recommendations data)"
echo ""
echo "In a real scenario, this would show:"
echo "   • Current monthly spend"
echo "   • Projected monthly spend after optimization"
echo "   • Savings percentage"
echo "   • Risk analysis (Performance, Availability, Complexity, Business)"
echo "   • Estimated downtime"
echo "   • Rollback complexity"
wait_for_user

# 6. Execution History
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo "6. View Optimization History"
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo ""
echo "Retrieving past optimization executions..."
response=$(curl -s $BASE_URL/api/optimize/history?days=30)

if command -v jq &> /dev/null; then
    total_exec=$(echo "$response" | jq -r '.summary.totalExecutions')
    success=$(echo "$response" | jq -r '.summary.successfulExecutions')
    total_savings=$(echo "$response" | jq -r '.summary.totalMonthlySavings')

    echo ""
    echo "📈 History Summary (Last 30 Days):"
    echo "   Total Executions: $total_exec"
    echo "   Successful: $success"
    echo "   Total Savings Achieved: \$$total_savings/month"
else
    print_json "$response"
fi
wait_for_user

# Summary
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo "✅ DEMO COMPLETE"
echo "━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━"
echo ""
echo "Key Features Demonstrated:"
echo "  ✓ Real-time AWS resource analysis"
echo "  ✓ ML-based recommendations with confidence scores"
echo "  ✓ Quick wins identification"
echo "  ✓ What-if scenario simulation"
echo "  ✓ Optimization history tracking"
echo ""
echo "Next Steps:"
echo "  • Open Swagger UI: http://localhost:8080/swagger-ui.html"
echo "  • Try executing optimizations (dry-run mode)"
echo "  • Explore individual resource type endpoints"
echo "  • Review H2 database: http://localhost:8080/h2-console"
echo ""
echo "For full API documentation, visit: http://localhost:8080/api-docs"
echo ""
