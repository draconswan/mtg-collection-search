package com.dswan.mtg.service;

import com.dswan.mtg.domain.entity.UserSummaryDto;
import com.dswan.mtg.dto.UserDetailsDto;
import com.dswan.mtg.entity.Role;
import com.dswan.mtg.entity.UserEntity;
import com.dswan.mtg.entity.UserRole;
import com.dswan.mtg.repository.RoleRepository;
import com.dswan.mtg.repository.UserRepository;
import lombok.AllArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
@AllArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    public void register(String email, String username, String rawPassword) {
        if (userRepository.findByUsername(username).isPresent()) {
            throw new IllegalArgumentException("Username already exists");
        }

        Optional<Role> role = roleRepository.findByName("ROLE_REGISTERED");

        UserEntity userEntity = new UserEntity();
        userEntity.setEmail(email);
        userEntity.setUsername(username);
        userEntity.setPassword(passwordEncoder.encode(rawPassword));
        Role registeredRole = role.orElseThrow(() -> new IllegalStateException("Default role not found"));
        userEntity.getRoles().add(registeredRole);

        userRepository.save(userEntity);
    }

    public void updateRole(String username, UserRole roleEnum) {
        UserEntity userEntity = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        Role role = roleRepository.findByName(roleEnum.toString())
                .orElseGet(() -> roleRepository.save(new Role(roleEnum.toString())));
        userEntity.getRoles().add(role);
        userRepository.save(userEntity);
    }

    public List<UserSummaryDto> getAllUserSummaries() {
        return userRepository.findAll().stream()
                .map(user -> new UserSummaryDto(
                        user.getId(),
                        user.getUsername(),
                        user.getEmail(),
                        user.getRoles().stream().map(Role::getName).sorted().toList()
                ))
                .toList();
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        UserEntity userEntity = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        return new UserDetailsDto(userEntity);
    }
}