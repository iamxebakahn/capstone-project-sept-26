package dev.zeba.userauthservice;

import dev.zeba.userauthservice.controller.UserController;
import dev.zeba.userauthservice.dto.UserDto;
import dev.zeba.userauthservice.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserControllerTests {

    @Mock
    UserRepository userRepo;

    @InjectMocks
    UserController userController;

    @Test
    void me_returns404_whenTokenIsValidButUserWasDeleted() {
        when(userRepo.findByEmail("ghost@example.com")).thenReturn(Optional.empty());
        var auth = new UsernamePasswordAuthenticationToken("ghost@example.com", null);

        ResponseEntity<UserDto> response = userController.me(auth);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).isNull();
        verify(userRepo).findByEmail("ghost@example.com");
    }
}
