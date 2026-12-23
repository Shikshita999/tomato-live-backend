package com.tomato.live.util;

/**
 * Geographic distance and ETA helpers using the Haversine formula.
 */
public final class GeoUtils {

    private static final double EARTH_RADIUS_KM = 6371.0;
    private static final double AVERAGE_RIDER_SPEED_KMH = 25.0; // urban scooter/bike speed

    private GeoUtils() {}

    public static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return EARTH_RADIUS_KM * c;
    }

    public static int estimateTravelMinutes(double distanceKm) {
        if (distanceKm <= 0.05) {
            return 1;
        }
        double minutes = (distanceKm / AVERAGE_RIDER_SPEED_KMH) * 60.0;
        return Math.max(1, (int) Math.ceil(minutes));
    }
}
