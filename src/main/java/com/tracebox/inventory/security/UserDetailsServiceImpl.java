package com.tracebox.inventory.security;

import com.tracebox.inventory.user.UserRepository;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class UserDetailsServiceImpl implements UserDetailsService {

    private final UserRepository userRepository;

    public UserDetailsServiceImpl(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /** Used by the login flow (DaoAuthenticationProvider); the username is the email. */
    @Override
    public UserPrincipal loadUserByUsername(String email) throws UsernameNotFoundException {
        return userRepository.findByEmailIgnoreCase(email)
                .map(UserPrincipal::of)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
    }

    /** Used by the JWT filter: tokens carry the user id, so an email change never breaks a session. */
    public UserPrincipal loadUserById(Long id) throws UsernameNotFoundException {
        return userRepository.findWithRoleById(id)
                .map(UserPrincipal::of)
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));
    }
}
