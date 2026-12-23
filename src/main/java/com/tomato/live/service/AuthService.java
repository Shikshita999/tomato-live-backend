package com.tomato.live.service;

import com.tomato.live.dto.AuthDtos.AuthResponse;
import com.tomato.live.dto.AuthDtos.LoginRequest;
import com.tomato.live.dto.AuthDtos.RegisterRequest;
import com.tomato.live.entity.Customer;
import com.tomato.live.entity.Restaurant;
import com.tomato.live.entity.Rider;
import com.tomato.live.entity.Role;
import com.tomato.live.entity.User;
import com.tomato.live.exception.ConflictException;
import com.tomato.live.repository.CustomerRepository;
import com.tomato.live.repository.RestaurantRepository;
import com.tomato.live.repository.RiderRepository;
import com.tomato.live.repository.UserRepository;
import com.tomato.live.security.CustomUserDetails;
import com.tomato.live.security.JwtTokenProvider;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final RestaurantRepository restaurantRepository;
    private final RiderRepository riderRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider jwtTokenProvider;

    public AuthService(UserRepository userRepository,
                       CustomerRepository customerRepository,
                       RestaurantRepository restaurantRepository,
                       RiderRepository riderRepository,
                       PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager,
                       JwtTokenProvider jwtTokenProvider) {
        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
        this.restaurantRepository = restaurantRepository;
        this.riderRepository = riderRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByUsername(request.username())) {
            throw new ConflictException("USERNAME_EXISTS", "Username already exists: " + request.username());
        }

        String userId = UUID.randomUUID().toString();
        String actorId = createDomainActor(userId, request);

        User user = new User(
                userId,
                request.username(),
                passwordEncoder.encode(request.password()),
                request.role(),
                actorId
        );
        userRepository.save(user);

        String token = jwtTokenProvider.generateToken(user.getId(), user.getUsername(), user.getRole(), user.getActorId());
        return new AuthResponse(token, user.getUsername(), user.getRole(), user.getActorId(), jwtTokenProvider.getExpirationMs());
    }

    public AuthResponse login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.username(), request.password())
        );
        CustomUserDetails principal = (CustomUserDetails) authentication.getPrincipal();
        String token = jwtTokenProvider.generateToken(
                principal.getUserId(),
                principal.getUsername(),
                principal.getRole(),
                principal.getActorId()
        );
        return new AuthResponse(token, principal.getUsername(), principal.getRole(), principal.getActorId(), jwtTokenProvider.getExpirationMs());
    }

    private String createDomainActor(String userId, RegisterRequest request) {
        String displayName = (request.name() != null && !request.name().isBlank()) ? request.name() : request.username();
        double lat = request.latitude() != null ? request.latitude() : 12.9716;
        double lon = request.longitude() != null ? request.longitude() : 77.5946;

        return switch (request.role()) {
            case CUSTOMER -> {
                Customer customer = new Customer(null, displayName, null, lat, lon, userId);
                yield customerRepository.save(customer).getId();
            }
            case RESTAURANT -> {
                Restaurant restaurant = new Restaurant(null, displayName, lat, lon, 15, userId);
                yield restaurantRepository.save(restaurant).getId();
            }
            case RIDER -> {
                int cap = request.capacity() != null && request.capacity() > 0 ? request.capacity() : 2;
                Rider rider = new Rider(null, displayName, cap, userId);
                yield riderRepository.save(rider).getId();
            }
            case ADMIN -> "admin-" + userId.substring(0, 8);
        };
    }
}
