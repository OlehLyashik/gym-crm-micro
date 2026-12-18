package com.epam.gym.security;

import com.epam.gym.dao.TraineeDao;
import com.epam.gym.dao.TrainerDao;
import com.epam.gym.dao.UserDao;
import com.epam.gym.entity.Trainee;
import com.epam.gym.entity.Trainer;
import com.epam.gym.entity.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomUserDetailsServiceTest {

    @Mock private UserDao userDao;
    @Mock private TraineeDao traineeDao;
    @Mock private TrainerDao trainerDao;
    @InjectMocks private CustomUserDetailsService service;

    private static User user(String username, boolean active) {
        return new User("First", "Last", username, "hashed-password", active);
    }

    private static Set<String> roles(UserDetails details) {
        return details.getAuthorities().stream()
                .map(a -> a.getAuthority())
                .collect(Collectors.toSet());
    }

    @Test
    void shouldResolveTraineeRole() {
        when(userDao.findByUsername("Oleh.Liashyk")).thenReturn(Optional.of(user("Oleh.Liashyk", true)));
        when(traineeDao.findByUsername("Oleh.Liashyk")).thenReturn(Optional.of(new Trainee()));

        UserDetails details = service.loadUserByUsername("Oleh.Liashyk");

        assertEquals("Oleh.Liashyk", details.getUsername());
        assertEquals("hashed-password", details.getPassword());
        assertEquals(Set.of("ROLE_TRAINEE"), roles(details));
        assertTrue(details.isEnabled());
    }

    @Test
    void shouldResolveTrainerRole() {
        when(userDao.findByUsername("John.Doe")).thenReturn(Optional.of(user("John.Doe", true)));
        when(traineeDao.findByUsername("John.Doe")).thenReturn(Optional.empty());
        when(trainerDao.findByUsername("John.Doe")).thenReturn(Optional.of(new Trainer()));

        UserDetails details = service.loadUserByUsername("John.Doe");

        assertEquals(Set.of("ROLE_TRAINER"), roles(details));
    }

    @Test
    void shouldFallBackToUserRoleWhenNeitherTraineeNorTrainer() {
        when(userDao.findByUsername("Plain.User")).thenReturn(Optional.of(user("Plain.User", true)));
        when(traineeDao.findByUsername("Plain.User")).thenReturn(Optional.empty());
        when(trainerDao.findByUsername("Plain.User")).thenReturn(Optional.empty());

        assertEquals(Set.of("ROLE_USER"), roles(service.loadUserByUsername("Plain.User")));
    }

    @Test
    void shouldMarkInactiveUserAsDisabled() {
        when(userDao.findByUsername("Oleh.Liashyk")).thenReturn(Optional.of(user("Oleh.Liashyk", false)));
        when(traineeDao.findByUsername("Oleh.Liashyk")).thenReturn(Optional.of(new Trainee()));

        assertFalse(service.loadUserByUsername("Oleh.Liashyk").isEnabled());
    }

    @Test
    void shouldTreatNullActiveFlagAsDisabled() {
        when(userDao.findByUsername("Oleh.Liashyk")).thenReturn(Optional.of(
                new User("Oleh", "Liashyk", "Oleh.Liashyk", "hashed-password", null)));
        when(traineeDao.findByUsername("Oleh.Liashyk")).thenReturn(Optional.of(new Trainee()));

        assertFalse(service.loadUserByUsername("Oleh.Liashyk").isEnabled());
    }

    @Test
    void shouldThrowWhenUserDoesNotExist() {
        when(userDao.findByUsername("Ghost")).thenReturn(Optional.empty());

        UsernameNotFoundException ex = assertThrows(UsernameNotFoundException.class,
                () -> service.loadUserByUsername("Ghost"));

        assertTrue(ex.getMessage().contains("Ghost"));
    }
}