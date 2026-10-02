package evrent.service;

import evrent.dto.TripLocationPointDTO;
import evrent.dto.TripLocationShareDTO;

import java.util.List;
import java.util.UUID;

public interface TripLocationService {
    TripLocationShareDTO generateShareLink(UUID bookingId);
    void logLocation(UUID bookingId, Double latitude, Double longitude);
    
    // API công khai cho người nhà xem
    TripLocationShareDTO getShareInfo(String shareToken);
    List<TripLocationPointDTO> getSharedLocations(String shareToken);
}
