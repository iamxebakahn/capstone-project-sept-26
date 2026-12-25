package dev.zeba.userauthservice.Service;

import dev.zeba.userauthservice.model.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwt;
import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;
import java.util.Date;
import java.util.Map;
import java.util.*;

@Service
public class JwtService {
    //2 variables from application properties
   /*
    private final SecretKey secretKey;
    private final long expirySeconds; //900ms = 15 mins

    //secret from env; key stored in encoded format: by default UTF-8 :
    //JWT_SECRET : should be min 32 chars, SHA256 requirement. Value to sign token: random text to sign token, refresh every now n then
    //banking system doesnt use refresh token
    public JwtService(@Value("${jwt.secret-key}") String secret, @Value("${jwt.expiration}") long expirySeconds) {
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirySeconds = expirySeconds;
    } */

    private final KeyPair keyPair;
    // The name of this key. A new key pair gets a new name, so a service that kept the old key asks again.
    private final String keyId = UUID.randomUUID().toString();
    private final long expirySeconds;
    private final String audience; //service for which token is generated

    // A new key pair every time the service starts. Tokens from before a restart stop working.
// A real system keeps its keys in a safe place and changes them on a schedule.
    public JwtService(@Value("${jwt.expiry-seconds}") long expirySeconds,
                      @Value("${jwt.audience}") String audience) {
        this.keyPair = newRsaKeyPair();
        this.expirySeconds = expirySeconds;
        this.audience = audience;
    }


    //JWT token : 3 parts: header, payload (JSON), signature: auth/user related info(username, roles): payload: every entry in payload is called claim
    //Some inbuilt claims in JWT: subject(email), expiration, issuer, issued at
    //Custom claims: role
    public String generateToken(User user){
    //Jwts: class used to build jwt; gives builder to set attributtes
        /* return Jwts.builder()
              .subject(user.getEmail())
                .issuedAt(new Date())
                .issuer("userAuthService")
                .expiration(new Date(System.currentTimeMillis() + expirySeconds * 1000))
                .claim("role",user.getRole().name()) //name converts enum to string since JWT is string based token ; all business logics can be passed in claims
                .signWith(secretKey)
                .compact(); //actually generates string of JWT : final builder step
                //configuration steps + .compact() to generate JWT

            //when checked on jwt.io the JWT from postman, it said signature verification failed coz it doesn't have secret key in its server, it is
        // in local server

        */

        // subject = user id (social-login users may have no email); email goes in its own claim when present
        Date now = new Date();
        JwtBuilder builder = Jwts.builder()
                .header().keyId(keyId).and()
                .subject(String.valueOf(user.getId()))
                .claim("role", user.getRole().name())
                .issuer("userauthservice")
                .audience().add(audience).and()
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expirySeconds * 1000));
        if (user.getEmail() != null) {
            builder.claim("email", user.getEmail());
        }
        return builder.signWith(keyPair.getPrivate(), Jwts.SIG.RS256).compact();
    }

    public Claims parseToken(String token){
        if (token == null || token.isBlank()) {
            throw new MalformedJwtException("Token must not be empty");
        }
       /* return Jwts.parser() //Building parser, telling parser key with which it should parse
                .verifyWith(secretKey) //Building parser, telling parser key with which it should parse
                .build() //Building parser, telling parser key with which it should parse
                .parseSignedClaims(token) //actually parsing token
                .getPayload(); //actually parsing token */

//        JwtParserBuilder builder = Jwts.parser();
//        builder = builder.verifyWith(secretKey);
//        JwtParser parser = builder.build();
//        Jws<Claims> jws = parser.parseSignedClaims(token);
//        Claims claims = jws.getPayload();
//        return claims;
        return Jwts.parser()
                .verifyWith(keyPair.getPublic())
                .build()
                .parseSignedClaims(token)
                .getPayload();


    }

    // The public key in the standard JSON form (a JWK). Anyone may read it.
    public Map<String, Object> publicKeyAsJwk() {
        RSAPublicKey key = (RSAPublicKey) keyPair.getPublic();
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        return Map.of(
                "kty", "RSA",
                "use", "sig",
                "alg", "RS256",
                "kid", keyId,
                "n", encoder.encodeToString(unsignedBytes(key.getModulus())),
                "e", encoder.encodeToString(unsignedBytes(key.getPublicExponent())));
    }

    // Every JVM ships RSA, so this never really fails; wrapping it keeps "throws" out of callers and tests.
    private static KeyPair newRsaKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("RSA is not available", e);
        }
    }

    private static byte[] unsignedBytes(BigInteger value) {
        byte[] bytes = value.toByteArray();
        return bytes[0] == 0 ? Arrays.copyOfRange(bytes, 1, bytes.length) : bytes;
    }
}
