package evrent.service;

import evrent.dto.AuthResponse;
import evrent.dto.ConfirmOAuthLinkRequest;
import evrent.dto.OAuthLoginRequest;
import evrent.dto.SubmitOAuthEmailRequest;

/** Social sign-in flows (see OAuthLoginServiceImpl). */
public interface OAuthLoginService {
    AuthResponse loginWithOAuth(OAuthLoginRequest request);
    AuthResponse submitOAuthEmail(SubmitOAuthEmailRequest request);
    AuthResponse confirmOAuthLink(ConfirmOAuthLinkRequest request);
    void resendOAuthLinkOtp(String email);
}
