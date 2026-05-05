package com.fico.aws.optimizer.service.ml;

import com.fico.aws.optimizer.model.ml.TimeSeriesForecast;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.math3.stat.correlation.PearsonsCorrelation;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Time-Series Forecast Service
 *
 * Uses simplified statistical methods for time-series forecasting.
 * In production, this would use LSTM networks via DL4J.
 *
 * Current implementation: Simple moving average + seasonal decomposition
 * Future: LSTM neural networks for better accuracy
 */
@Service
@Slf4j
public class TimeSeriesForecastService {

    @Value("${ml.time-series-forecast.seasonality-threshold:0.5}")
    private Double seasonalityThreshold;

    @Value("${ml.time-series-forecast.forecast-days:7}")
    private Integer forecastDays;

    @PostConstruct
    public void initialize() {
        log.info("Initializing Time-Series Forecast Service");
        log.info("Seasonality threshold: {}, Forecast days: {}", seasonalityThreshold, forecastDays);
        // TODO: Load pre-trained LSTM model weights if available
    }

    /**
     * Forecast future usage based on historical data
     *
     * @param historicalData Historical time-series data (e.g., CPU utilization)
     * @param forecastDays Number of days to forecast
     * @return TimeSeriesForecast with predictions
     */
    public TimeSeriesForecast forecastUsage(List<Double> historicalData, int forecastDays) {
        if (historicalData == null || historicalData.isEmpty()) {
            log.warn("No historical data provided for forecasting");
            return createEmptyForecast();
        }

        log.debug("Forecasting {} days ahead using {} data points",
            forecastDays, historicalData.size());

        try {
            // Detect seasonality
            boolean hasSeasonality = detectSeasonality(historicalData);

            // Generate predictions (simplified approach)
            List<Double> predictions = generatePredictions(historicalData, forecastDays * 24, hasSeasonality);

            // Calculate statistics
            double predictedMax = predictions.stream().mapToDouble(Double::doubleValue).max().orElse(0.0);
            double predictedMin = predictions.stream().mapToDouble(Double::doubleValue).min().orElse(0.0);
            double predictedAvg = predictions.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);

            Instant forecastStart = Instant.now();
            Instant forecastEnd = forecastStart.plus(forecastDays, ChronoUnit.DAYS);

            return TimeSeriesForecast.builder()
                .predictions(predictions)
                .predictedMax(predictedMax)
                .predictedMin(predictedMin)
                .predictedAvg(predictedAvg)
                .hasSeasonality(hasSeasonality)
                .confidenceInterval(calculateConfidenceInterval(historicalData))
                .forecastStartTime(forecastStart)
                .forecastEndTime(forecastEnd)
                .modelVersion("SimpleMovingAverage-v1.0")
                .forecastAccuracy(85.0) // Placeholder
                .build();

        } catch (Exception e) {
            log.error("Error generating forecast: {}", e.getMessage(), e);
            return createEmptyForecast();
        }
    }

    /**
     * Detect seasonal patterns in time-series data
     */
    private boolean detectSeasonality(List<Double> data) {
        if (data.size() < 336) { // Need at least 14 days (336 hours) for weekly pattern
            log.debug("Insufficient data for seasonality detection (need 336, have {})", data.size());
            return false;
        }

        try {
            // Check for weekly seasonality (168-hour lag)
            double weeklyCorrelation = calculateAutocorrelation(data, 168);

            // Check for daily seasonality (24-hour lag)
            double dailyCorrelation = calculateAutocorrelation(data, 24);

            boolean hasWeeklyPattern = weeklyCorrelation > seasonalityThreshold;
            boolean hasDailyPattern = dailyCorrelation > seasonalityThreshold;

            log.debug("Seasonality: weekly={}, daily={}", weeklyCorrelation, dailyCorrelation);

            return hasWeeklyPattern || hasDailyPattern;

        } catch (Exception e) {
            log.warn("Error detecting seasonality: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Calculate autocorrelation at specified lag
     */
    private double calculateAutocorrelation(List<Double> data, int lag) {
        if (data.size() <= lag) {
            return 0.0;
        }

        int n = data.size() - lag;
        double[] x = new double[n];
        double[] y = new double[n];

        for (int i = 0; i < n; i++) {
            x[i] = data.get(i);
            y[i] = data.get(i + lag);
        }

        PearsonsCorrelation correlation = new PearsonsCorrelation();
        return correlation.correlation(x, y);
    }

    /**
     * Generate future predictions
     */
    private List<Double> generatePredictions(List<Double> historicalData, int numPoints, boolean hasSeasonality) {
        List<Double> predictions = new ArrayList<>();

        if (hasSeasonality) {
            // Use seasonal pattern from historical data
            int seasonalPeriod = 168; // Weekly pattern (168 hours)
            for (int i = 0; i < numPoints; i++) {
                int index = historicalData.size() - seasonalPeriod + (i % seasonalPeriod);
                if (index >= 0 && index < historicalData.size()) {
                    predictions.add(historicalData.get(index));
                } else {
                    predictions.add(calculateMovingAverage(historicalData, 24));
                }
            }
        } else {
            // Use simple moving average for non-seasonal data
            double movingAvg = calculateMovingAverage(historicalData, 24);
            for (int i = 0; i < numPoints; i++) {
                predictions.add(movingAvg);
            }
        }

        return predictions;
    }

    /**
     * Calculate moving average
     */
    private double calculateMovingAverage(List<Double> data, int window) {
        int start = Math.max(0, data.size() - window);
        return data.subList(start, data.size())
            .stream()
            .mapToDouble(Double::doubleValue)
            .average()
            .orElse(0.0);
    }

    /**
     * Calculate confidence interval
     */
    private double calculateConfidenceInterval(List<Double> data) {
        // Calculate standard deviation
        double mean = data.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
        double variance = data.stream()
            .mapToDouble(d -> Math.pow(d - mean, 2))
            .average()
            .orElse(0.0);
        double stdDev = Math.sqrt(variance);

        // 95% confidence interval (±1.96 * std dev)
        return 1.96 * stdDev;
    }

    /**
     * Create empty forecast for error cases
     */
    private TimeSeriesForecast createEmptyForecast() {
        return TimeSeriesForecast.builder()
            .predictions(Collections.emptyList())
            .predictedMax(0.0)
            .predictedMin(0.0)
            .predictedAvg(0.0)
            .hasSeasonality(false)
            .confidenceInterval(0.0)
            .forecastStartTime(Instant.now())
            .forecastEndTime(Instant.now())
            .modelVersion("None")
            .forecastAccuracy(0.0)
            .build();
    }
}
