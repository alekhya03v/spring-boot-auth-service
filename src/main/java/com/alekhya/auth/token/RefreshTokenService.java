package com.alekhya.auth.token;

import com.alekhya.auth.common.UnauthorizedException;
import com.alekhya.auth.user.User;
import com.alekhya.auth.user.UserRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.UpdateItemRequest;

@Service
public class RefreshTokenService {

    private static final String TABLE_NAME = "refresh_tokens";
    private final DynamoDbClient dynamoDbClient;
    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final SecureRandom secureRandom = new SecureRandom();

    public RefreshTokenService(DynamoDbClient dynamoDbClient, JwtService jwtService, UserRepository userRepository) {
        this.dynamoDbClient = dynamoDbClient;
        this.jwtService = jwtService;
        this.userRepository = userRepository;
    }

    public TokenResponse createTokenPair(User user) {
        String refreshToken = newRefreshToken();
        Instant now = Instant.now();
        Instant expiry = now.plus(7, ChronoUnit.DAYS);
        Map<String, AttributeValue> item = Map.of(
                "tokenHash", string(hash(refreshToken)),
                "userId", string(user.getId().toString()),
                "createdAt", string(now.toString()),
                "expiresAt", number(expiry.getEpochSecond()),
                "active", AttributeValue.builder().bool(true).build());
        dynamoDbClient.putItem(PutItemRequest.builder().tableName(TABLE_NAME).item(item).build());
        return new TokenResponse(jwtService.createAccessToken(user.getId(), user.getRole()), refreshToken);
    }

    public TokenResponse rotate(String refreshToken) {
        String tokenHash = hash(refreshToken);
        try {
            dynamoDbClient.updateItem(UpdateItemRequest.builder()
                    .tableName(TABLE_NAME)
                    .key(Map.of("tokenHash", string(tokenHash)))
                    .updateExpression("SET active = :false")
                    .conditionExpression("attribute_exists(tokenHash) AND active = :true AND expiresAt > :now")
                    .expressionAttributeValues(Map.of(
                            ":true", AttributeValue.builder().bool(true).build(),
                            ":false", AttributeValue.builder().bool(false).build(),
                            ":now", number(Instant.now().getEpochSecond())))
                    .build());
        } catch (ConditionalCheckFailedException exception) {
            throw new UnauthorizedException("Refresh token is invalid, expired, or already used");
        }

        String userId = getUserId(tokenHash);
        User user = userRepository.findById(UUID.fromString(userId))
                .orElseThrow(() -> new UnauthorizedException("User no longer exists"));
        return createTokenPair(user);
    }

    public void revoke(String refreshToken) {
        try {
            dynamoDbClient.updateItem(UpdateItemRequest.builder()
                    .tableName(TABLE_NAME)
                    .key(Map.of("tokenHash", string(hash(refreshToken))))
                    .updateExpression("SET active = :false")
                    .conditionExpression("attribute_exists(tokenHash) AND active = :true")
                    .expressionAttributeValues(Map.of(
                            ":true", AttributeValue.builder().bool(true).build(),
                            ":false", AttributeValue.builder().bool(false).build()))
                    .build());
        } catch (ConditionalCheckFailedException exception) {
            throw new UnauthorizedException("Refresh token is invalid or already used");
        }
    }

    private String getUserId(String tokenHash) {
        return dynamoDbClient.getItem(request -> request.tableName(TABLE_NAME)
                        .key(Map.of("tokenHash", string(tokenHash))))
                .item().get("userId").s();
    }

    private String newRefreshToken() {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hash(String value) {
        try {
            return Base64.getUrlEncoder().withoutPadding().encodeToString(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("Could not hash refresh token", exception);
        }
    }

    private AttributeValue string(String value) { return AttributeValue.builder().s(value).build(); }
    private AttributeValue number(long value) { return AttributeValue.builder().n(Long.toString(value)).build(); }
}
