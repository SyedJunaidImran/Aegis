package com.aegis.event.seeder;

import com.aegis.event.dto.EventResponse;
import com.aegis.event.repository.EventRepository;
import com.aegis.event.service.EventService;
import com.aegis.user.entity.Role;
import com.aegis.user.entity.User;
import com.aegis.user.repository.UserRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("DemoEventSeeder Security Tests")
class DemoEventSeederSecurityTest {

    @Test
    @DisplayName("Should be disabled by default (matchIfMissing = false)")
    void shouldBeDisabledByDefault() {
        ConditionalOnProperty annotation = DemoEventSeeder.class.getAnnotation(ConditionalOnProperty.class);
        assertThat(annotation).isNotNull();
        assertThat(annotation.name()).containsExactly("aegis.seeding.demo-events.enabled");
        assertThat(annotation.havingValue()).isEqualTo("true");
        assertThat(annotation.matchIfMissing()).isFalse();
    }

    @Test
    @DisplayName("Should throw clear error when creating organizer without configured password")
    void shouldRejectMissingPasswordWhenNoOrganizerExists() {
        EventService eventService = mock(EventService.class);
        EventRepository eventRepository = mock(EventRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);

        when(userRepository.findByEmail(any())).thenReturn(Optional.empty());

        DemoEventSeeder seeder = new DemoEventSeeder(eventService, eventRepository, userRepository, passwordEncoder);
        ReflectionTestUtils.setField(seeder, "demoOrganizerEmail", "organizer@aegis.com");
        ReflectionTestUtils.setField(seeder, "demoOrganizerPassword", "");

        assertThatThrownBy(seeder::seedDemoEvents)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("AEGIS_DEMO_ORGANIZER_PASSWORD");

        verify(userRepository, never()).save(any());
        verify(passwordEncoder, never()).encode(any());
    }

    @Test
    @DisplayName("Should reject organizer password shorter than 12 characters")
    void shouldRejectWeakShortPassword() {
        EventService eventService = mock(EventService.class);
        EventRepository eventRepository = mock(EventRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);

        when(userRepository.findByEmail(any())).thenReturn(Optional.empty());

        DemoEventSeeder seeder = new DemoEventSeeder(eventService, eventRepository, userRepository, passwordEncoder);
        ReflectionTestUtils.setField(seeder, "demoOrganizerEmail", "organizer@aegis.com");
        ReflectionTestUtils.setField(seeder, "demoOrganizerPassword", "short123!");

        assertThatThrownBy(seeder::seedDemoEvents)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 12 characters");

        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("Should preserve existing organizer account without modifying or resetting password")
    void shouldNotModifyExistingOrganizerAccount() {
        EventService eventService = mock(EventService.class);
        EventRepository eventRepository = mock(EventRepository.class);
        UserRepository userRepository = mock(UserRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);

        User existingOrganizer = User.builder()
                .id(42L)
                .email("organizer@aegis.com")
                .fullName("Existing Organizer")
                .passwordHash("$2a$12$existingProtectedPasswordHashValue")
                .role(Role.ROLE_ORGANIZER)
                .build();

        when(userRepository.findByEmail("organizer@aegis.com")).thenReturn(Optional.of(existingOrganizer));
        when(eventRepository.existsByTitle(any())).thenReturn(true);

        DemoEventSeeder seeder = new DemoEventSeeder(eventService, eventRepository, userRepository, passwordEncoder);
        ReflectionTestUtils.setField(seeder, "demoOrganizerEmail", "organizer@aegis.com");
        ReflectionTestUtils.setField(seeder, "demoOrganizerPassword", "CompletelyDifferentPassword!2026");

        int created = seeder.seedDemoEvents();

        assertThat(created).isZero();
        assertThat(existingOrganizer.getPasswordHash()).isEqualTo("$2a$12$existingProtectedPasswordHashValue");
        verify(userRepository, never()).save(any());
        verify(passwordEncoder, never()).encode(any());
        verify(eventService, never()).createEvent(any(), any());
    }
}
