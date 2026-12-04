package net.rdevelopment.rsnow.weather;

public record Preset(String name, double weight, int minSeconds, int maxSeconds, double particles, double accumulation, int maxLayers, double wind, double cold, double haze) {}
