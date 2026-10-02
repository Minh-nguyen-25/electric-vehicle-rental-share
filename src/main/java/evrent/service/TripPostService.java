package evrent.service;

import evrent.dto.TripPostRequest;
import evrent.dto.TripPostResponse;
import evrent.enums.GenderPreference;
import evrent.enums.TripPostType;
import evrent.enums.TripVehicleType;

import java.util.List;
import java.util.UUID;

public interface TripPostService {
    TripPostResponse createPost(TripPostRequest request);
    TripPostResponse updatePost(UUID postId, TripPostRequest request);
    TripPostResponse getPost(UUID postId);
    List<TripPostResponse> searchPosts(String origin, String destination, TripPostType postType, TripVehicleType vehicleType, GenderPreference genderPref);
    List<TripPostResponse> getMyPosts();
    void cancelPost(UUID postId);
    void checkAndExpirePosts(); // For CronJob
}
