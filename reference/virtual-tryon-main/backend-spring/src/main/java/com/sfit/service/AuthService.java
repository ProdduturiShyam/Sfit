package com.sfit.service;

import com.sfit.dto.auth.AuthResponse;
import com.sfit.dto.auth.SendOtpRequest;
import com.sfit.dto.auth.UserDto;
import com.sfit.dto.auth.VerifyOtpRequest;
import com.sfit.exception.ResourceNotFoundException;
import com.sfit.model.User;
import com.sfit.repository.UserRepository;
import com.sfit.security.AuthenticatedUser;
import com.sfit.security.JwtTokenService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final int MAX_OTP_ATTEMPTS = 5;

    private final UserRepository userRepository;
    private final WebClient webClient;
    private final JwtTokenService jwtTokenService;
    private final SecureRandom secureRandom = new SecureRandom();

    @Value("${twilio.account.sid:}")
    private String twilioAccountSid;

    @Value("${twilio.auth.token:}")
    private String twilioAuthToken;

    @Value("${twilio.phone.number:}")
    private String twilioPhoneNumber;

    private final Map<String, OtpData> otpStore = new ConcurrentHashMap<>();

    public AuthService(UserRepository userRepository, WebClient webClient, JwtTokenService jwtTokenService) {
        this.userRepository = userRepository;
        this.webClient = webClient;
        this.jwtTokenService = jwtTokenService;
    }

    private static class OtpData {
        private final String otp;
        private final long expiresAt;
        private final AtomicInteger failedAttempts = new AtomicInteger(0);

        public OtpData(String otp, long expiresAt) {
            this.otp = otp;
            this.expiresAt = expiresAt;
        }

        public String getOtp() { return otp; }
        public long getExpiresAt() { return expiresAt; }
        public int incrementAttempts() { return failedAttempts.incrementAndGet(); }
    }

    public AuthResponse sendOtp(SendOtpRequest request) {
        String phoneNumber = request.getPhoneNumber();
        String generatedOtp = String.valueOf(1000 + secureRandom.nextInt(9000));
        long expiresAt = System.currentTimeMillis() + (5 * 60 * 1000);

        otpStore.put(phoneNumber, new OtpData(generatedOtp, expiresAt));

        if (twilioAccountSid != null && !twilioAccountSid.isBlank() && !twilioAccountSid.contains("your_twilio")) {
            log.info("[SFit Auth] Sending OTP SMS to phone ending in {}", phoneNumber.substring(Math.max(0, phoneNumber.length() - 4)));
            sendTwilioSms(phoneNumber, generatedOtp);
        } else {
            log.info("[SFit Auth Mock] Twilio not configured. Mock OTP for {} is: {}", phoneNumber, generatedOtp);
        }

        return AuthResponse.builder()
                .success(true)
                .message("OTP verification code sent successfully to your phone!")
                .build();
    }

    public AuthResponse verifyOtp(VerifyOtpRequest request) {
        String phoneNumber = request.getPhoneNumber();
        String otp = request.getOtp();

        OtpData storedData = otpStore.get(phoneNumber);
        if (storedData == null) {
            throw new IllegalArgumentException("No active OTP request found for this mobile number. Please send OTP again.");
        }

        if (System.currentTimeMillis() > storedData.getExpiresAt()) {
            otpStore.remove(phoneNumber);
            throw new IllegalArgumentException("The OTP has expired. Please request a new OTP.");
        }

        boolean matches = MessageDigest.isEqual(
                storedData.getOtp().getBytes(StandardCharsets.UTF_8),
                otp.getBytes(StandardCharsets.UTF_8)
        );
        if (!matches) {
            int attempts = storedData.incrementAttempts();
            if (attempts >= MAX_OTP_ATTEMPTS) {
                otpStore.remove(phoneNumber);
                throw new IllegalArgumentException("Too many incorrect OTP attempts. Please request a new OTP.");
            }
            throw new IllegalArgumentException("Incorrect OTP. Please try again.");
        }

        otpStore.remove(phoneNumber);

        User user = userRepository.findByPhoneNumber(phoneNumber)
                .orElseGet(() -> {
                    String part1 = phoneNumber.length() >= 5 ? phoneNumber.substring(0, 5) : phoneNumber;
                    String part2 = phoneNumber.length() >= 10 ? phoneNumber.substring(5) : "";
                    User newUser = User.builder()
                            .id("usr_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12))
                            .phoneNumber(phoneNumber)
                            .name(String.format("SFit Shopper (+91 %s %s)", part1, part2))
                            .role("USER")
                            .createdAt(Instant.now().toString())
                            .build();
                    return userRepository.save(newUser);
                });

        String token = jwtTokenService.generateToken(user.getId(), user.getPhoneNumber(), user.getRole());

        return AuthResponse.builder()
                .success(true)
                .message("Login successful.")
                .token(token)
                .user(toDto(user))
                .build();
    }

    public UserDto getCurrentUser(AuthenticatedUser authUser) {
        User user = userRepository.findById(authUser.userId())
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated user not found"));
        return toDto(user);
    }

    private UserDto toDto(User user) {
        return UserDto.builder()
                .id(user.getId())
                .phoneNumber(user.getPhoneNumber())
                .name(user.getName())
                .role(user.getRole())
                .createdAt(user.getCreatedAt())
                .build();
    }

    private void sendTwilioSms(String phoneNumber, String otpCode) {
        try {
            String formattedTo = "+91" + phoneNumber;
            String messageBody = "Your SFit login verification code is " + otpCode + ". Valid for 5 minutes.";
            String url = "https://api.twilio.com/2010-04-01/Accounts/" + twilioAccountSid + "/Messages.json";
            String authHeader = "Basic " + Base64.getEncoder().encodeToString((twilioAccountSid + ":" + twilioAuthToken).getBytes(StandardCharsets.UTF_8));

            webClient.post()
                    .uri(url)
                    .header(HttpHeaders.AUTHORIZATION, authHeader)
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_FORM_URLENCODED_VALUE)
                    .body(BodyInserters.fromFormData("To", formattedTo)
                            .with("From", twilioPhoneNumber)
                            .with("Body", messageBody))
                    .retrieve()
                    .bodyToMono(String.class)
                    .block();
            log.info("[Twilio SMS Success] SMS sent to {}", formattedTo);
        } catch (Exception e) {
            log.warn("[Twilio SMS Error] Failed to send real SMS: {}", e.getMessage());
        }
    }
}
