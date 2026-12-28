package com.finanzas.identity.adapter.in.web;

import com.finanzas.identity.adapter.in.web.dto.AccountDeletionRequest;
import com.finanzas.identity.adapter.in.web.dto.AppearanceRequest;
import com.finanzas.identity.adapter.in.web.dto.ChangePasswordRequest;
import com.finanzas.identity.adapter.in.web.dto.EmailSentResponse;
import com.finanzas.identity.adapter.in.web.dto.ForgotPasswordRequest;
import com.finanzas.identity.adapter.in.web.dto.LanguageRequest;
import com.finanzas.identity.adapter.in.web.dto.LoginRequest;
import com.finanzas.identity.adapter.in.web.dto.ProfileRequest;
import com.finanzas.identity.adapter.in.web.dto.RefreshRequest;
import com.finanzas.identity.adapter.in.web.dto.RegisterRequest;
import com.finanzas.identity.adapter.in.web.dto.ResetPasswordRequest;
import com.finanzas.identity.adapter.in.web.dto.TokenResponse;
import com.finanzas.identity.adapter.in.web.dto.UserResponse;
import com.finanzas.identity.adapter.in.web.dto.VerifyEmailRequest;
import com.finanzas.identity.adapter.in.web.mapper.AuthWebMapper;
import com.finanzas.identity.application.port.in.ChangePasswordUseCase;
import com.finanzas.identity.application.port.in.DeleteAccountUseCase;
import com.finanzas.identity.application.port.in.ForgotPasswordUseCase;
import com.finanzas.identity.application.port.in.GetCurrentUserQuery;
import com.finanzas.identity.application.port.in.LoginUseCase;
import com.finanzas.identity.application.port.in.LoginUseCase.LoginCommand;
import com.finanzas.identity.application.port.in.LogoutUseCase;
import com.finanzas.identity.application.port.in.RefreshSessionUseCase;
import com.finanzas.identity.application.port.in.RegisterUserUseCase;
import com.finanzas.identity.application.port.in.RegisterUserUseCase.RegisterUserCommand;
import com.finanzas.identity.application.port.in.ResetPasswordUseCase;
import com.finanzas.identity.application.port.in.UpdateProfileUseCase;
import com.finanzas.identity.application.port.in.VerifyEmailUseCase;
import com.finanzas.shared.domain.UserId;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Adaptador de entrada HTTP del tag Auth del contrato (openapi.yaml). Solo traduce HTTP a comandos y de vuelta:
 * las reglas viven en el dominio y los casos de uso.
 */
@RestController
@RequestMapping("/api/v1")
class AuthController {

    private final RegisterUserUseCase register;
    private final LoginUseCase login;
    private final RefreshSessionUseCase refresh;
    private final LogoutUseCase logout;
    private final ForgotPasswordUseCase forgotPassword;
    private final ResetPasswordUseCase resetPassword;
    private final ChangePasswordUseCase changePassword;
    private final GetCurrentUserQuery currentUser;
    private final UpdateProfileUseCase updateProfile;
    private final VerifyEmailUseCase verifyEmail;
    private final DeleteAccountUseCase deletion;

    AuthController(RegisterUserUseCase register, LoginUseCase login, RefreshSessionUseCase refresh, LogoutUseCase logout,
                   ForgotPasswordUseCase forgotPassword, ResetPasswordUseCase resetPassword,
                   ChangePasswordUseCase changePassword, GetCurrentUserQuery currentUser,
                   UpdateProfileUseCase updateProfile, VerifyEmailUseCase verifyEmail, DeleteAccountUseCase deletion) {
        this.register = register;
        this.login = login;
        this.refresh = refresh;
        this.logout = logout;
        this.forgotPassword = forgotPassword;
        this.resetPassword = resetPassword;
        this.changePassword = changePassword;
        this.currentUser = currentUser;
        this.updateProfile = updateProfile;
        this.verifyEmail = verifyEmail;
        this.deletion = deletion;
    }

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    Mono<TokenResponse> register(@Valid @RequestBody RegisterRequest body) {
        return register.register(new RegisterUserCommand(body.name(), body.email(), body.password(), body.timezone(), body.baseCurrency(),
                !Boolean.FALSE.equals(body.createWorkspace())))
                .map(AuthWebMapper::toResponse);
    }

    @PostMapping("/auth/login")
    Mono<TokenResponse> login(@Valid @RequestBody LoginRequest body) {
        return login.login(new LoginCommand(body.email(), body.password())).map(AuthWebMapper::toResponse);
    }

    @PostMapping("/auth/refresh")
    Mono<TokenResponse> refresh(@Valid @RequestBody RefreshRequest body) {
        return refresh.refresh(body.refreshToken()).map(AuthWebMapper::toResponse);
    }

    @PostMapping("/auth/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> logout(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody RefreshRequest body) {
        return logout.logout(userId(jwt), body.refreshToken());
    }

    @PostMapping("/auth/forgot-password")
    @ResponseStatus(HttpStatus.ACCEPTED)
    Mono<Void> forgotPassword(@Valid @RequestBody ForgotPasswordRequest body) {
        return forgotPassword.requestReset(body.email());
    }

    @PostMapping("/auth/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest body) {
        return resetPassword.reset(body.token(), body.newPassword());
    }

    @PostMapping("/auth/change-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> changePassword(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ChangePasswordRequest body) {
        return changePassword.change(userId(jwt), body.currentPassword(), body.newPassword());
    }

    @PostMapping("/auth/verify-email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    Mono<Void> verifyEmail(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody VerifyEmailRequest body) {
        return verifyEmail.verify(userId(jwt), body.token());
    }

    @PostMapping("/auth/resend-verification")
    Mono<EmailSentResponse> resendVerification(@AuthenticationPrincipal Jwt jwt) {
        return verifyEmail.resend(userId(jwt)).map(EmailSentResponse::new);
    }

    @GetMapping("/me")
    Mono<UserResponse> me(@AuthenticationPrincipal Jwt jwt) {
        return currentUser.get(userId(jwt)).map(AuthWebMapper::toResponse);
    }

    @PutMapping("/me")
    Mono<UserResponse> updateMe(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ProfileRequest body) {
        return updateProfile.update(userId(jwt), body.name()).map(AuthWebMapper::toResponse);
    }

    @PutMapping("/me/appearance")
    Mono<UserResponse> updateAppearance(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AppearanceRequest body) {
        return updateProfile.updateAppearance(userId(jwt), body.accentColor()).map(AuthWebMapper::toResponse);
    }

    @PutMapping("/me/language")
    Mono<UserResponse> updateLanguage(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody LanguageRequest body) {
        return updateProfile.updateLanguage(userId(jwt), body.language()).map(AuthWebMapper::toResponse);
    }

    @PostMapping("/me/deletion")
    Mono<UserResponse> requestDeletion(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody AccountDeletionRequest body) {
        return deletion.request(userId(jwt), body.password(), body.choices()).map(AuthWebMapper::toResponse);
    }

    @DeleteMapping("/me/deletion")
    Mono<UserResponse> cancelDeletion(@AuthenticationPrincipal Jwt jwt) {
        return deletion.cancel(userId(jwt)).map(AuthWebMapper::toResponse);
    }

    private static UserId userId(Jwt jwt) {
        return UserId.of(jwt.getSubject());
    }
}
