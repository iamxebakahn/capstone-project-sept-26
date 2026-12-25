package dev.zeba.userauthservice.Service;

import dev.zeba.userauthservice.model.Role;
import dev.zeba.userauthservice.model.User;
import dev.zeba.userauthservice.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class SocialLoginService {
    private final UserRepository userRepository;

    // Find the person by provider and the provider's id. Never by email.
    // A new person always starts as CUSTOMER. A provider cannot make anyone an ADMIN.
    public User findOrCreate(String provider, String providerUserId) {
        return userRepository.findByProviderAndProviderUserId(provider, providerUserId)
                .orElseGet(() -> {
                    User user = new User();
                    user.setProvider(provider);
                    user.setProviderUserId(providerUserId);
                    user.setRole(Role.USER);
                    return userRepository.save(user);
                });
    }
}
