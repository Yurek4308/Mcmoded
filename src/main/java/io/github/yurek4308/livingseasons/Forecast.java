package io.github.yurek4308.livingseasons;

/**
 * Weather that is on its way.
 *
 * @param ticks how long it will last
 */
public record Forecast(Weather weather, float severity, int ticks) {
}
