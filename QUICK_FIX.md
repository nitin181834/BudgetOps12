# Quick Fix for SSO Support

## Problem
AWS SDK missing SSO modules needed for SSO-based profiles.

## Solution Applied
Added these dependencies to pom.xml:
- `software.amazon.awssdk:sso`
- `software.amazon.awssdk:ssooidc`

## Steps to Fix

### 1. Rebuild Maven Project

**Option A: In IntelliJ**
1. Right-click on `pom.xml`
2. Click "Maven" → "Reload Project"
3. Wait for dependencies to download

**Option B: Command Line**
```bash
cd /Users/nitinjangir/DM_archetype/DEVOPS/aws/aws-cost-optimizer
mvn clean install
```

### 2. Login to AWS SSO

```bash
aws sso login --profile int_admin
```

This will:
- Open your browser
- Authenticate with AWS SSO
- Store valid credentials

### 3. Restart Backend

**In IntelliJ:**
1. Stop the running application (red stop button)
2. Start it again (green play button)

**Or via command line:**
```bash
mvn spring-boot:run
```

### 4. Test

1. Open http://localhost:4200
2. Select int_admin profile
3. Click "Analyze Resources"
4. Should work without errors!

## What This Fixes

Before:
```
❌ To use Sso related properties in the 'int_admin' profile,
   the 'sso' service module must be on the class path.
```

After:
```
✅ Creating EC2 client for profile: int_admin, region: us-west-2
✅ Analyzing EC2 instances with profile: int_admin
✅ Found X EC2 instances
```

## Alternative: Use Non-SSO Profile

If you want to skip SSO for now, you can create a simple profile with access keys:

**Edit ~/.aws/credentials:**
```ini
[dev-local]
aws_access_key_id = YOUR_ACCESS_KEY
aws_secret_access_key = YOUR_SECRET_KEY
```

**Edit ~/.aws/config:**
```ini
[profile dev-local]
region = us-west-2
```

Then use `dev-local` profile in the UI instead of SSO-based profiles.

**⚠️ Never commit access keys to git!**
