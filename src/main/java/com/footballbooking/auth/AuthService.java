package com.footballbooking.auth;

import com.footballbooking.auth.AuthDtos.AuthResponse;
import com.footballbooking.auth.AuthDtos.LoginRequest;
import com.footballbooking.auth.AuthDtos.RegisterRequest;
import com.footballbooking.common.BadRequestException;
import com.footballbooking.common.ConflictException;
import com.footballbooking.user.Role;
import com.footballbooking.user.User;
import com.footballbooking.user.UserRepository;
import com.footballbooking.user.UserResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("Email đã được sử dụng");
        }
        Role role = request.role() == null ? Role.PLAYER : request.role();
        if (role == Role.ADMIN) {
            throw new BadRequestException("Không thể tự đăng ký tài khoản ADMIN");
        }
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setFullName(request.fullName().trim());
        user.setPhone(request.phone());
        user.setRole(role);
        userRepository.save(user);
        return toResponse(new AuthUser(user));
    }

    public AuthResponse login(LoginRequest request) {
        var auth = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.email().trim().toLowerCase(), request.password()));
        return toResponse((AuthUser) auth.getPrincipal());
    }

    private AuthResponse toResponse(AuthUser user) {
        return new AuthResponse(jwtService.generateToken(user), "Bearer", jwtService.expirationSeconds(),
                UserResponse.from(user.user()));
    }
}
