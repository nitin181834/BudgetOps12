package com.fico.aws.optimizer.model.ml;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

/**
 * Time-Series Forecast Results
 *
 * Contains predictions and metadata from LSTM forecasting model
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TimeSeriesForecast {

    private List<Double> predictions;          // Future data points (e.g., 7 days × 24 hours = 168 values)
    private Double predictedMax;               // Maximum predicted value
    private Double predictedAvg;               // Average predicted value
    private Double predictedMin;               // Minimum predicted value
    private Boolean hasSeasonality;            // Whether seasonal pattern was detected
    private Double confidenceInterval;         // Prediction confidence (±X%)
    private Instant forecastStartTime;         // When the forecast begins
    private Instant forecastEndTime;           // When the forecast ends
    private String modelVersion;               // LSTM model version used
    private Double forecastAccuracy;           // Historical accuracy of model (%)
}
