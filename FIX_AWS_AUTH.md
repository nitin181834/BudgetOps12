# AWS Authentication Fix Guide

## Problem Identified

Your AWS profiles are configured for AWS SSO, but the SSO session has expired. This is causing the authentication errors:

```
Error when retrieving token from sso: Token has expired and refresh failed
```

## Solution: Refresh AWS SSO Session

### Step 1: Login to AWS SSO

Run this command to start the SSO login flow:

```bash
aws sso login --profile int_admin
```

This will:
1. Open your browser to the AWS SSO login page
2. Ask you to authorize the login
3. Store a new valid token

### Step 2: Verify the login worked

```bash
aws sts get-caller-identity --profile int_admin
```

You should see your account details (not an error).

### Step 3: Restart the backend

After refreshing your SSO credentials, restart the Spring Boot backend:

1. Stop the current backend (in IntelliJ, click the red stop button)
2. Start it again

The backend will now be able to use your fresh SSO credentials.

## Alternative: Use Static Credentials for Development

If you don't want to use SSO (which expires frequently), you can set up static access keys:

### Option A: Environment Variables

```bash
export AWS_ACCESS_KEY_ID=your_access_key_here
export AWS_SECRET_ACCESS_KEY=your_secret_key_here
export AWS_DEFAULT_REGION=us-west-2
```

Then restart the backend.

### Option B: Update ~/.aws/credentials

Add credentials to the profile:

```ini
[int_admin]
aws_access_key_id = YOUR_ACCESS_KEY
aws_secret_access_key = YOUR_SECRET_KEY
region = us-west-2
```

**Note:** Never commit these credentials to git!

## Testing After Fix

1. Login to AWS SSO: `aws sso login --profile int_admin`
2. Verify: `aws s3 ls --profile int_admin` (should list buckets)
3. Restart backend
4. Open frontend: http://localhost:4200
5. Select int_admin profile
6. Click Analyze Resources

You should no longer see authentication errors in the backend logs.

## About CORS Errors

The CORS error you mentioned is likely a side effect of the authentication failing. Once the AWS credentials are fixed, the CORS error should also go away.

If CORS errors persist after fixing AWS auth, check:
- Backend CORS configuration in `CorsConfig.java`
- Make sure backend is running on port 8085
- Frontend proxy is configured correctly in `proxy.conf.json`

## Profiles Available

Based on your AWS config, you have these profiles:
- `int_admin` (Integration - Account: 780944133628)
- `dev_admin` (Development - Account: 350063297140)
- `ort_admin` (ORT - Account: 747476286628)
- `iam_admin` (IAM - Account: 767397953963)
- `ddm_poweruser` (DDM PowerUser - Account: 253638474890)
- `ddm1_admin` (DDM1 - Account: 337520918029)
- `ddm2_admin` (DDM2 - Account: 337520918029)

You'll need to run `aws sso login --profile PROFILE_NAME` for each profile you want to use.

## Quick Test Command

Test if a profile works:
```bash
aws sts get-caller-identity --profile int_admin
```

Success output:
```json
{
    "UserId": "...",
    "Account": "780944133628",
    "Arn": "arn:aws:sts::780944133628:assumed-role/..."
}
```
