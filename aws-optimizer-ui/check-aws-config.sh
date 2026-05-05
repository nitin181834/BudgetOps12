#!/bin/bash

echo "=== Checking AWS Configuration ==="
echo ""
echo "AWS Credentials File (~/.aws/credentials):"
if [ -f ~/.aws/credentials ]; then
    echo "File exists"
    echo "Profiles found:"
    grep '^\[' ~/.aws/credentials | sed 's/\[//g' | sed 's/\]//g'
else
    echo "❌ File not found"
fi

echo ""
echo "AWS Config File (~/.aws/config):"
if [ -f ~/.aws/config ]; then
    echo "File exists"  
    echo "Profiles found:"
    grep '^\[profile' ~/.aws/config | sed 's/\[profile //g' | sed 's/\]//g'
else
    echo "❌ File not found"
fi

echo ""
echo "Testing profile resolution:"
aws configure list --profile int_admin 2>&1 | head -5
