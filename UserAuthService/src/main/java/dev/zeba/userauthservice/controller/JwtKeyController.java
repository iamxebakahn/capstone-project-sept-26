package dev.zeba.userauthservice.controller;

import dev.zeba.userauthservice.Service.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class JwtKeyController {
    private final JwtService jwtService;

    // Any service can read this address and check our tokens. No call to us per request.
    @GetMapping("/.well-known/jwks.json")
    public Map<String, Object> jwks() {
        return Map.of("keys", List.of(jwtService.publicKeyAsJwk()));
    }

//    @GetMapping("/google/me")
//    public String callGoogle(
//            @RegisteredOAuth2AuthorizedClient("google") OAuth2AuthorizedClient client) {
//        return RestClient.create().get()
//                .uri("https://www.googleapis.com/oauth2/v3/userinfo")
//                .header("Authorization", "Bearer " + client.getAccessToken().getTokenValue())
//                .retrieve().body(String.class);
//    }
}
