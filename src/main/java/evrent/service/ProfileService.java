package evrent.service;

import evrent.dto.UpdateProfileRequest;
import evrent.entity.Profile;

import java.util.List;
import java.util.UUID;

public interface ProfileService {
    Profile getProfileById(UUID id);
    Profile getProfileByPhone(String phone);
    Profile updateProfile(UUID id, UpdateProfileRequest request);
    List<Profile> getAllProfiles();
}
