package evrent.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.List;

@Service
@Slf4j
public class RoutingService {

    private final RestTemplate restTemplate;
    private static final String OSRM_TABLE_URL = "http://router.project-osrm.org/table/v1/driving/";

    public RoutingService() {
        this.restTemplate = new RestTemplate();
    }

    /**
     * Get driving distances from a source to multiple destinations.
     * @param sourceLat Latitude of source
     * @param sourceLng Longitude of source
     * @param destinations List of double[] {lat, lng} for destinations
     * @return List of distances in kilometers, corresponding to the destinations list order.
     */
    public List<Double> getDrivingDistances(double sourceLat, double sourceLng, List<double[]> destinations) {
        if (destinations.isEmpty()) {
            return new ArrayList<>();
        }

        StringBuilder urlBuilder = new StringBuilder(OSRM_TABLE_URL);
        // Source is index 0
        urlBuilder.append(sourceLng).append(",").append(sourceLat);

        for (double[] dest : destinations) {
            urlBuilder.append(";").append(dest[1]).append(",").append(dest[0]);
        }

        urlBuilder.append("?sources=0&annotations=distance");

        List<Double> resultDistances = new ArrayList<>();
        try {
            OsrmTable response = restTemplate.getForObject(urlBuilder.toString(), OsrmTable.class);
            if (response != null && "Ok".equals(response.code())) {
                List<List<Number>> distances = response.distances();
                if (distances != null && !distances.isEmpty()) {
                    List<Number> sourceToAll = distances.get(0);
                    // sourceToAll[0] is distance to self (0), destinations start at index 1
                    for (int i = 1; i < sourceToAll.size(); i++) {
                        Number distMeters = sourceToAll.get(i);
                        if (distMeters != null) {
                            resultDistances.add(distMeters.doubleValue() / 1000.0); // Convert to km
                        } else {
                            resultDistances.add(Double.MAX_VALUE); // Unreachable
                        }
                    }
                    return resultDistances;
                }
            }
        } catch (Exception e) {
            log.error("Failed to call OSRM API: {}", e.getMessage());
        }

        // Fallback: If API fails, return straight-line distances (Haversine)
        log.warn("Falling back to straight-line distances due to API failure");
        for (double[] dest : destinations) {
            resultDistances.add(haversineDistance(sourceLat, sourceLng, dest[0], dest[1]));
        }
        
        return resultDistances;
    }

    private double haversineDistance(double lat1, double lon1, double lat2, double lon2) {
        double R = 6371; // Earth radius in km
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
                   Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
                   Math.sin(dLon / 2) * Math.sin(dLon / 2);
        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
        return R * c;
    }

    /** The part of an OSRM table response that is used. */
    private record OsrmTable(String code, List<List<Number>> distances) {
    }
}
