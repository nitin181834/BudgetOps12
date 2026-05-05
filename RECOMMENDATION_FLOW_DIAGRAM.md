# AWS Cost Optimizer - Recommendation Flow

## High-Level Architecture

```
┌─────────────────────────────────────────────────────────────────┐
│                     AWS Cost Optimizer                          │
│                                                                 │
│  ┌─────────────┐    ┌──────────────┐    ┌─────────────────┐  │
│  │   Angular   │───▶│ Spring Boot  │───▶│  AWS Services   │  │
│  │  Frontend   │    │   Backend    │    │  (CloudWatch)   │  │
│  └─────────────┘    └──────────────┘    └─────────────────┘  │
│        │                    │                     │            │
│        │                    │                     │            │
│    User selects        Analyzes using      Fetches real       │
│    AWS profile         rule-based logic    metrics (30 days)  │
└─────────────────────────────────────────────────────────────────┘
```

## Data Collection Flow

```
┌──────────────────────────────────────────────────────────────────┐
│ STEP 1: Fetch EC2 Instance List                                 │
└──────────────────────────────────────────────────────────────────┘
                              ▼
                    ┌─────────────────┐
                    │   EC2 Client    │
                    │ (AWS SDK v2)    │
                    └─────────────────┘
                              │
                              ▼
                DescribeInstancesRequest
                              │
                              ▼
        ┌─────────────────────────────────────┐
        │  Get all instances in account       │
        │  (Limited to first 20 for demo)     │
        └─────────────────────────────────────┘
                              │
                              ▼

┌──────────────────────────────────────────────────────────────────┐
│ STEP 2: Collect CloudWatch Metrics for Each Instance            │
└──────────────────────────────────────────────────────────────────┘
                              ▼
                ┌────────────────────────┐
                │  CloudWatch Client     │
                │  GetMetricStatistics   │
                └────────────────────────┘
                              │
        ┌─────────────────────┼─────────────────────┐
        │                     │                     │
        ▼                     ▼                     ▼
  CPUUtilization         NetworkIn            NetworkOut
  (Average, 30 days)     (Sum, 30 days)      (Sum, 30 days)
        │                     │                     │
        └─────────────────────┴─────────────────────┘
                              │
                              ▼

┌──────────────────────────────────────────────────────────────────┐
│ STEP 3: Calculate Average CPU Over 30 Days                      │
└──────────────────────────────────────────────────────────────────┘
                              ▼
        ┌─────────────────────────────────────┐
        │  Data Points (1-hour intervals):    │
        │  - Day 1: 12%, 15%, 18%, ...        │
        │  - Day 2: 10%, 14%, 16%, ...        │
        │  - ...                              │
        │  - Day 30: 11%, 13%, 17%, ...       │
        └─────────────────────────────────────┘
                              │
                              ▼
        ┌─────────────────────────────────────┐
        │  Average CPU = Sum(all hourly       │
        │                averages) / count    │
        │                                     │
        │  Example: 12.5% average CPU         │
        └─────────────────────────────────────┘
                              │
                              ▼

┌──────────────────────────────────────────────────────────────────┐
│ STEP 4: Apply Thresholds to Classify Instance                   │
└──────────────────────────────────────────────────────────────────┘
                              ▼
                ┌────────────────────────┐
                │   CPU Thresholds:      │
                │   - Idle: < 5%         │
                │   - Underutilized: <20%│
                │   - Overprovisioned:<70│
                └────────────────────────┘
                              │
        ┌─────────────────────┼─────────────────────┐
        │                     │                     │
        ▼                     ▼                     ▼
   CPU < 5%            5% < CPU < 20%         CPU > 20%
   IDLE INSTANCE       UNDERUTILIZED         NORMAL/BUSY
        │                     │                     │
        ▼                     ▼                     ▼
  Terminate          Rightsize (downsize)    Schedule stop/start
  (save 100%)        (save 30-50%)           (save 50%)
```

## Recommendation Generation Flow

```
┌──────────────────────────────────────────────────────────────────┐
│                    RECOMMENDATION ENGINE                         │
└──────────────────────────────────────────────────────────────────┘
                              ▼
        ┌─────────────────────────────────────┐
        │  For each resource:                 │
        │  Check resource type                │
        └─────────────────────────────────────┘
                              │
        ┌─────────────────────┼─────────────────────┐
        │                     │                     │
        ▼                     ▼                     ▼
    EC2 Instance          RDS Instance          S3 Bucket
        │                     │                     │
        ▼                     ▼                     ▼
┌────────────────┐    ┌────────────────┐    ┌────────────────┐
│ EC2 Rules:     │    │ RDS Rules:     │    │ S3 Rules:      │
│ 1. Terminate   │    │ 1. Rightsize   │    │ 1. Lifecycle   │
│ 2. Rightsize   │    │ 2. Stop idle   │    │ 2. Storage     │
│ 3. Schedule    │    │                │    │    class       │
└────────────────┘    └────────────────┘    └────────────────┘
        │                     │                     │
        └─────────────────────┴─────────────────────┘
                              │
                              ▼

┌──────────────────────────────────────────────────────────────────┐
│                    CONFIDENCE SCORING                            │
└──────────────────────────────────────────────────────────────────┘
                              ▼
        ┌─────────────────────────────────────┐
        │  Calculate 5 Sub-Scores:            │
        │                                     │
        │  1. Data Quality (25% weight)       │
        │     - CloudWatch coverage           │
        │     - Metric completeness           │
        │                                     │
        │  2. Pattern Consistency (30%)       │
        │     - Usage stability               │
        │     - Low variance                  │
        │                                     │
        │  3. Cost Impact (20%)               │
        │     - Savings magnitude             │
        │     - ROI                          │
        │                                     │
        │  4. Risk Assessment (15%)           │
        │     - Downtime required?            │
        │     - Performance risk              │
        │                                     │
        │  5. Business Impact (10%)           │
        │     - Criticality                   │
        │     - Dependencies                  │
        └─────────────────────────────────────┘
                              │
                              ▼
        ┌─────────────────────────────────────┐
        │  Overall Confidence Score:          │
        │                                     │
        │  Score = (DQ*0.25) + (PC*0.30) +    │
        │          (CI*0.20) + (RA*0.15) +    │
        │          (BI*0.10)                  │
        │                                     │
        │  Example: 82% (High Confidence)     │
        └─────────────────────────────────────┘
                              │
                              ▼

┌──────────────────────────────────────────────────────────────────┐
│                    FILTERING & SORTING                           │
└──────────────────────────────────────────────────────────────────┘
                              ▼
        ┌─────────────────────────────────────┐
        │  Filter recommendations:            │
        │  - Confidence >= 60%                │
        │  - Monthly savings >= $10           │
        └─────────────────────────────────────┘
                              │
                              ▼
        ┌─────────────────────────────────────┐
        │  Sort by monthly savings            │
        │  (highest first)                    │
        └─────────────────────────────────────┘
                              │
                              ▼
        ┌─────────────────────────────────────┐
        │  Return recommendations to          │
        │  frontend for display               │
        └─────────────────────────────────────┘
```

## Decision Tree Example

```
┌─────────────────────────────────────────────────────────────────┐
│            EC2 Instance: web-server-prod                        │
│            Type: t3.xlarge ($121.47/month)                      │
└─────────────────────────────────────────────────────────────────┘
                              ▼
        ┌─────────────────────────────────────┐
        │  CloudWatch Metrics (30 days):      │
        │  - Average CPU: 12.5%               │
        │  - Peak CPU: 35%                    │
        │  - Minimum CPU: 3%                  │
        └─────────────────────────────────────┘
                              │
                              ▼
                     ┌────────────────┐
                     │  Is CPU < 5%?  │
                     └────────────────┘
                        │          │
                       NO          YES
                        │           └──▶ TERMINATE
                        │               (Save 100%)
                        ▼
               ┌────────────────┐
               │  Is CPU < 20%? │
               └────────────────┘
                   │          │
                  YES         NO
                   │           └──▶ Continue to
                   │               schedule check
                   ▼
          ┌─────────────────────┐
          │  RIGHTSIZE          │
          │  t3.xlarge          │
          │      ↓              │
          │  t3.large           │
          │                     │
          │  Save: $60.73/month │
          │  Confidence: 82%    │
          └─────────────────────┘
                   │
                   ▼
          ┌─────────────────────┐
          │  Calculate risk:    │
          │  - Stop/start needed│
          │  - Peak CPU 35%     │
          │    (within limits)  │
          │  Risk: LOW          │
          └─────────────────────┘
                   │
                   ▼
          ┌─────────────────────┐
          │  RECOMMENDATION:    │
          │  ✅ Downsize to     │
          │     t3.large        │
          └─────────────────────┘
```

## Cost Calculation Example

```
┌──────────────────────────────────────────────────────────────────┐
│                    COST CALCULATION                              │
└──────────────────────────────────────────────────────────────────┘

Instance: t3.xlarge
Hourly rate: $0.1664/hour
Hours per month: 730

┌─────────────────────────────────────┐
│  Current Monthly Cost:              │
│  $0.1664 × 730 = $121.47            │
└─────────────────────────────────────┘
                │
                ▼
┌─────────────────────────────────────┐
│  Recommended: t3.large              │
│  Hourly rate: $0.0832/hour          │
│  New monthly cost:                  │
│  $0.0832 × 730 = $60.74             │
└─────────────────────────────────────┘
                │
                ▼
┌─────────────────────────────────────┐
│  Savings Calculation:               │
│                                     │
│  Monthly: $121.47 - $60.74          │
│         = $60.73/month              │
│                                     │
│  Annual: $60.73 × 12                │
│        = $728.76/year               │
│                                     │
│  3-Year: $60.73 × 36                │
│        = $2,186.28                  │
│                                     │
│  Percentage: ($60.73/$121.47)*100   │
│            = 50%                    │
└─────────────────────────────────────┘
```

## Instance Downsizing Map

```
┌──────────────────────────────────────────────────────────────────┐
│               INSTANCE TYPE DOWNSIZING                           │
└──────────────────────────────────────────────────────────────────┘

T3 Series (General Purpose):
┌────────────┐    ┌────────────┐    ┌────────────┐
│ t3.2xlarge │───▶│ t3.xlarge  │───▶│  t3.large  │
│ $0.3328/hr │    │ $0.1664/hr │    │ $0.0832/hr │
│ 8 vCPU     │    │ 4 vCPU     │    │ 2 vCPU     │
│ 32 GB RAM  │    │ 16 GB RAM  │    │ 8 GB RAM   │
└────────────┘    └────────────┘    └────────────┘
                                          │
                                          ▼
                                    ┌────────────┐
                                    │ t3.medium  │
                                    │ $0.0416/hr │
                                    │ 2 vCPU     │
                                    │ 4 GB RAM   │
                                    └────────────┘

M5 Series (Compute Optimized):
┌────────────┐    ┌────────────┐    ┌────────────┐
│ m5.2xlarge │───▶│ m5.xlarge  │───▶│  m5.large  │
│ $0.384/hr  │    │ $0.192/hr  │    │ $0.096/hr  │
│ 8 vCPU     │    │ 4 vCPU     │    │ 2 vCPU     │
│ 32 GB RAM  │    │ 16 GB RAM  │    │ 8 GB RAM   │
└────────────┘    └────────────┘    └────────────┘

C5 Series (Compute Intensive):
┌────────────┐    ┌────────────┐
│ c5.xlarge  │───▶│  c5.large  │
│ $0.17/hr   │    │ $0.085/hr  │
│ 4 vCPU     │    │ 2 vCPU     │
│ 8 GB RAM   │    │ 4 GB RAM   │
└────────────┘    └────────────┘
```

## Confidence Score Visualization

```
┌──────────────────────────────────────────────────────────────────┐
│                   CONFIDENCE SCORE BREAKDOWN                     │
└──────────────────────────────────────────────────────────────────┘

Example: Rightsizing t3.xlarge → t3.large

┌─────────────────────────────────────────────────────────┐
│ Data Quality (Weight: 25%)                              │
│ ████████████████████████████████████████████ 85%        │
│ Good: 30 days of CloudWatch data, no gaps               │
└─────────────────────────────────────────────────────────┘

┌─────────────────────────────────────────────────────────┐
│ Pattern Consistency (Weight: 30%)                       │
│ ████████████████████████████████████████ 80%            │
│ Good: Consistent low CPU (12-15%) over 30 days          │
└─────────────────────────────────────────────────────────┘

┌─────────────────────────────────────────────────────────┐
│ Cost Impact (Weight: 20%)                               │
│ █████████████████████████████████████████████ 90%       │
│ High: $60.73/month savings (50% reduction)              │
└─────────────────────────────────────────────────────────┘

┌─────────────────────────────────────────────────────────┐
│ Risk Assessment (Weight: 15%)                           │
│ ███████████████████████████████████████ 75%             │
│ Medium: Requires stop/start, peak at 35%                │
└─────────────────────────────────────────────────────────┘

┌─────────────────────────────────────────────────────────┐
│ Business Impact (Weight: 10%)                           │
│ ████████████████████████████████████████ 80%            │
│ Moderate: Web server, can tolerate brief downtime       │
└─────────────────────────────────────────────────────────┘

        ┌─────────────────────────────────────┐
        │  Overall Confidence Score:          │
        │  ████████████████████████████ 82%   │
        │                                     │
        │  Calculation:                       │
        │  (85×0.25) + (80×0.30) + (90×0.20)  │
        │  + (75×0.15) + (80×0.10) = 82%      │
        └─────────────────────────────────────┘
```

## Timeline of Recommendation

```
┌──────────────────────────────────────────────────────────────────┐
│                      RECOMMENDATION TIMELINE                     │
└──────────────────────────────────────────────────────────────────┘

Day -30                  Day -15                   Day 0 (Today)
  │                        │                          │
  ▼                        ▼                          ▼
┌────┐                  ┌────┐                     ┌────┐
│ 12%│ CPU              │ 13%│ CPU                 │ 12%│ CPU
└────┘                  └────┘                     └────┘
  │                        │                          │
  └────────────────────────┴──────────────────────────┘
                          │
                          ▼
              ┌──────────────────────┐
              │  Analyze 30 days     │
              │  Average CPU: 12.5%  │
              └──────────────────────┘
                          │
                          ▼
              ┌──────────────────────┐
              │  Generate            │
              │  Recommendation      │
              │  (Confidence: 82%)   │
              └──────────────────────┘
                          │
                          ▼
              ┌──────────────────────┐
              │  Display in UI       │
              │  Valid for 7 days    │
              └──────────────────────┘
                          │
                          ▼
Day +1        Day +2      Day +3      Day +4-7      Day +8
  │             │           │             │            │
  │             │           │             │            ▼
  │             │           │             │     ┌───────────┐
  │             │           │             │     │Recommendation
  │             │           │             │     │ expires   │
  │             │           │             │     └───────────┘
  │             │           │             │
  │             │           │             ▼
  │             │           │      ┌─────────────┐
  │             │           │      │ Still valid │
  │             │           │      │ to apply    │
  │             │           │      └─────────────┘
  │             │           │
  │             │           ▼
  │             │    ┌────────────────┐
  │             │    │ User reviews   │
  │             │    │ recommendation │
  │             │    └────────────────┘
  │             │
  │             ▼
  │      ┌──────────────┐
  │      │ User clicks  │
  │      │ "Simulate"   │
  │      └──────────────┘
  │
  ▼
┌──────────────┐
│ User clicks  │
│ "View        │
│  Details"    │
└──────────────┘
```

## No AI/ML Currently Used

```
┌──────────────────────────────────────────────────────────────────┐
│                  WHAT'S NOT BEING USED                           │
└──────────────────────────────────────────────────────────────────┘

❌ Machine Learning Models
   - No neural networks
   - No decision trees
   - No clustering algorithms
   - No anomaly detection models

❌ AI Services
   - No AWS SageMaker
   - No AutoML platforms
   - No pre-trained models

❌ Pattern Recognition AI
   - No time-series forecasting (LSTM, Prophet)
   - No seasonal decomposition
   - No trend prediction

✅ What IS Used:
   - Rule-based logic (if/else statements)
   - Statistical thresholds (< 5%, < 20%)
   - Simple averages (mean of 30-day metrics)
   - Hardcoded mappings (t3.xlarge → t3.large)
   - Basic math (cost calculations)
```

## Where ML Could Be Added (Future)

```
┌──────────────────────────────────────────────────────────────────┐
│              POTENTIAL ML ENHANCEMENTS (FUTURE)                  │
└──────────────────────────────────────────────────────────────────┘

1. Time-Series Forecasting:
   ┌────────────────────┐       ┌────────────────────┐
   │  Historical CPU    │──▶ML─▶│  Future CPU        │
   │  (30 days)         │       │  Prediction        │
   │  [12%, 15%, ...]   │       │  [14%, 16%, ...]   │
   └────────────────────┘       └────────────────────┘

2. Intelligent Instance Matching:
   ┌────────────────────┐       ┌────────────────────┐
   │  Workload Profile: │──▶ML─▶│  Best Instance:    │
   │  - CPU: 15%        │       │  - Not just -1 size│
   │  - Memory: 40%     │       │  - Consider all    │
   │  - Network: High   │       │    options         │
   └────────────────────┘       └────────────────────┘

3. Risk Prediction:
   ┌────────────────────┐       ┌────────────────────┐
   │  Past Rollbacks +  │──▶ML─▶│  Probability of    │
   │  Resource Metadata │       │  Success: 85%      │
   └────────────────────┘       └────────────────────┘

4. Natural Language Explanations:
   ┌────────────────────┐       ┌────────────────────┐
   │  Recommendation    │──▶LLM─▶│  "Your web server  │
   │  Data              │       │  runs at 12% CPU.  │
   │                    │       │  Based on similar  │
   │                    │       │  workloads..."     │
   └────────────────────┘       └────────────────────┘
```
