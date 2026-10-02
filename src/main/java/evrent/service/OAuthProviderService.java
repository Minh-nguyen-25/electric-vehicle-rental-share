package evrent.service;

import evrent.dto.OAuthLoginRequest;
import evrent.dto.OAuthUserInfo;

public interface OAuthProviderService {
    OAuthUserInfo loadUserInfo(String provider, OAuthLoginRequest request);
}
