package evrent.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.geo.Circle;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RedisGeoService {

    private final RedisTemplate<String, String> redisTemplate;
    private static final String VEHICLE_GEO_KEY = "evrent:vehicles:locations";

    public void addVehicleLocation(String vehicleId, double lat, double lng) {
        Point point = new Point(lng, lat); // Redis geo expects longitude first
        redisTemplate.opsForGeo().add(VEHICLE_GEO_KEY, point, vehicleId);
    }

    public void removeVehicleLocation(String vehicleId) {
        redisTemplate.opsForGeo().remove(VEHICLE_GEO_KEY, vehicleId);
    }

    public List<String> findNearbyVehicles(double lat, double lng, double radiusKm) {
        Point center = new Point(lng, lat);
        Distance radius = new Distance(radiusKm, Metrics.KILOMETERS);
        Circle circle = new Circle(center, radius);

        RedisGeoCommands.GeoRadiusCommandArgs args = RedisGeoCommands.GeoRadiusCommandArgs.newGeoRadiusArgs()
                .includeDistance()
                .sortAscending();

        GeoResults<RedisGeoCommands.GeoLocation<String>> results = redisTemplate.opsForGeo().radius(VEHICLE_GEO_KEY, circle, args);
        
        if (results == null) {
            return List.of();
        }

        return results.getContent().stream()
                .map(result -> result.getContent().getName())
                .collect(Collectors.toList());
    }
}
