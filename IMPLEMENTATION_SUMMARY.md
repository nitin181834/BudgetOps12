# AWS Cost Optimizer - Profile-Based Backend Integration

## Summary

Successfully implemented profile-based AWS credential management to fix authentication errors. The system now correctly uses the AWS profile selected by the user in the Angular frontend.

## Issues Identified & Fixed

### 1. ✅ Backend Not Using User-Selected Profile
**Problem:** Backend used singleton AWS clients with DefaultCredentialsProvider, couldn't handle per-request profile selection.

**Solution:** Implemented `AwsClientFactory` with `ProfileCredentialsProvider` to create AWS clients dynamically based on HTTP headers.

### 2. ✅ CORS Blocking Custom Headers
**Problem:** CORS configuration didn't allow `X-AWS-Profile` and `X-AWS-Region` headers, causing requests to fail.

**Solution:** Updated `CorsConfig.java` to whitelist these custom headers.

### 3. ⚠️ AWS SSO Token Expired
**Problem:** AWS profiles use SSO authentication, but SSO session has expired.

**Action Required:** Run `aws sso login --profile int_admin` to refresh credentials.

## Files Modified

### Backend (Java/Spring Boot)

1. **AwsClientFactory.java** (NEW)
   - Location: `src/main/java/com/fico/aws/optimizer/service/AwsClientFactory.java`
   - Purpose: Create AWS SDK clients per (profile, region) combination
   - Features: Client caching, ProfileCredentialsProvider, auto-cleanup

2. **ResourceAnalysisController.java** (UPDATED)
   - Added `@RequestHeader` parameters for X-AWS-Profile and X-AWS-Region
   - All endpoints now pass profile/region to services

3. **RecommendationController.java** (UPDATED)
   - Added profile/region header parameters
   - Pass to analyzer services

4. **Analyzer Services** (ALL UPDATED)
   - EC2AnalyzerService.java
   - RDSAnalyzerService.java
   - EBSAnalyzerService.java
   - S3AnalyzerService.java
   - DynamoDBAnalyzerService.java
   - Changed from singleton client injection to AwsClientFactory
   - Accept profile/region parameters

5. **CorsConfig.java** (UPDATED)
   - Added X-AWS-Profile and X-AWS-Region to allowed headers

### Frontend (Angular)

6. **aws-optimizer.service.ts** (UPDATED)
   - Location: `aws-optimizer-ui/src/app/services/aws-optimizer.service.ts`
   - Modified `getHeaders()` to send profile/region headers
   - Updated all API methods to require profile and region parameters

7. **dashboard.component.ts** (UPDATED)
   - Location: `aws-optimizer-ui/src/app/components/dashboard/dashboard.component.ts`
   - Extract profile/region from AuthService
   - Pass to optimizer service API calls
   - Added validation for missing profile/region

## How It Works Now

```
1. User selects profile "int_admin" in Angular UI
   ↓
2. Dashboard extracts: profile="int_admin", region="us-west-2"
   ↓
3. HTTP GET /api/resources/analyze
   Headers:
     X-AWS-Profile: int_admin
     X-AWS-Region: us-west-2
   ↓
4. Spring controller receives headers
   ↓
5. AwsClientFactory creates AWS clients:
   ProfileCredentialsProvider("int_admin") → ~/.aws/credentials
   ↓
6. Analyzer services use profile-specific clients
   ↓
7. AWS APIs called with correct credentials
   ↓
8. Real resource data returned to frontend
```

## Next Steps

### 1. Refresh AWS SSO Credentials (REQUIRED)

```bash
# Login to AWS SSO
aws sso login --profile int_admin

# Verify it worked
aws sts get-caller-identity --profile int_admin

# Should return your account info (not an error)
```

### 2. Restart Backend

After refreshing SSO credentials:
1. Stop Spring Boot application (red stop button in IntelliJ)
2. Start it again
3. Backend will now use fresh credentials

### 3. Test the Application

```bash
# Terminal 1: Start backend (if not already running)
cd /Users/nitinjangir/DM_archetype/DEVOPS/aws/aws-cost-optimizer
mvn spring-boot:run

# Terminal 2: Start frontend (if not already running)
cd /Users/nitinjangir/DM_archetype/DEVOPS/aws/aws-optimizer-ui
npm start
```

### 4. Verify in Browser

1. Open http://localhost:4200
2. Login (or use mock mode)
3. Select "Integration (int_admin)" account
4. Select "int_admin" profile
5. Click "Analyze Resources"
6. Check backend logs - should see:
   ```
   Creating EC2 client for profile: int_admin, region: us-west-2
   Analyzing EC2 instances with profile: int_admin
   Found X EC2 instances
   ```
7. Check for errors - should NOT see:
   ```
   ❌ The security token included in the request is invalid
   ❌ The provided token is malformed or otherwise invalid
   ```

## AWS Profile Configuration

Your available profiles (from ~/.aws/config):

| Profile | Account ID | Region | Status |
|---------|-----------|--------|--------|
| int_admin | 780944133628 | us-west-2 | SSO - Needs login |
| dev_admin | 350063297140 | us-west-2 | SSO - Needs login |
| ort_admin | 747476286628 | us-west-2 | SSO - Needs login |
| iam_admin | 767397953963 | us-west-2 | SSO - Needs login |
| ddm_poweruser | 253638474890 | ap-south-1 | SSO - Needs login |
| ddm1_admin | 337520918029 | us-west-2 | SSO - Needs login |
| ddm2_admin | 337520918029 | us-west-2 | SSO - Needs login |

Login command for each profile:
```bash
aws sso login --profile PROFILE_NAME
```

## Troubleshooting

### Backend Logs Still Show Authentication Errors

**Cause:** SSO credentials not refreshed or expired again.

**Fix:**
```bash
aws sso login --profile int_admin
# Then restart backend
```

### CORS Errors in Browser Console

**Cause:** Backend not allowing custom headers (should be fixed now).

**Verify:** Check that CorsConfig.java includes X-AWS-Profile and X-AWS-Region.

**Alternative:** Restart backend after the CORS fix.

### Profile Not Found Error

**Cause:** Profile name mismatch between frontend and ~/.aws/config.

**Fix:** Verify profile names match exactly (case-sensitive):
```bash
grep '^\[profile' ~/.aws/config
```

### "No credentials" Error

**Cause:** ProfileCredentialsProvider can't find credentials for profile.

**Fix:**
1. Check profile exists: `aws configure list --profile PROFILE_NAME`
2. Login to SSO: `aws sso login --profile PROFILE_NAME`
3. For non-SSO profiles, add to ~/.aws/credentials

### Alternative: Use Mock Data for Development

If you want to skip AWS authentication during development:

1. Create a mock mode in the backend
2. Return fake data from analyzer services
3. Set environment variable: `MOCK_AWS=true`

This would require additional backend changes but useful for frontend development.

## Testing Checklist

- [ ] AWS SSO login successful: `aws sso login --profile int_admin`
- [ ] AWS credentials verified: `aws sts get-caller-identity --profile int_admin`
- [ ] Backend restarted after SSO login
- [ ] Frontend running on http://localhost:4200
- [ ] Backend running on http://localhost:8085
- [ ] Can select profile in UI
- [ ] Analyze Resources works without errors
- [ ] Backend logs show correct profile: `Creating EC2 client for profile: int_admin`
- [ ] No CORS errors in browser console
- [ ] Dashboard displays real AWS resource data

## Architecture Decisions

### Why Header-Based Approach?

**Alternatives Considered:**
1. ThreadLocal context - Complex, memory leaks
2. Session-based - Stateful, doesn't support concurrent profiles
3. Request-scoped beans - More Spring boilerplate

**Chosen:** HTTP headers
- Simple and explicit
- Stateless (RESTful)
- Easy to test
- Works with concurrent users
- Clear request tracing

### Why Client Caching?

**Without caching:** Every API call creates new AWS clients → slow, wasteful

**With caching:**
- First request for (profile, region) creates client
- Subsequent requests reuse cached client
- Improves performance
- Thread-safe with ConcurrentHashMap
- Cleaned up on shutdown via @PreDestroy

### Why ProfileCredentialsProvider?

**DefaultCredentialsProvider chain:**
1. Environment variables
2. System properties
3. EC2 instance metadata
4. **Cannot select specific profile**

**ProfileCredentialsProvider:**
- Explicitly loads named profile from ~/.aws/credentials or ~/.aws/config
- Supports SSO profiles
- Matches AWS CLI behavior

## Success Metrics

✅ Implementation complete
✅ All backend services updated
✅ All frontend services updated
✅ CORS configuration fixed

⏳ Pending: AWS SSO login (user action required)

Once SSO is refreshed:
- Backend authentication errors will disappear
- Real AWS resource data will be displayed
- All 7 profiles will work correctly

## Additional Resources

- `FIX_AWS_AUTH.md` - Step-by-step authentication fix guide
- Backend logs: `/Users/nitinjangir/DM_archetype/DEVOPS/aws/aws-cost-optimizer/logs/aws-optimizer.log`
- AWS SDK docs: https://docs.aws.amazon.com/sdk-for-java/latest/developer-guide/credentials-profiles.html
- AWS SSO docs: https://docs.aws.amazon.com/cli/latest/userguide/cli-configure-sso.html
