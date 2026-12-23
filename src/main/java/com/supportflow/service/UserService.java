package com.supportflow.service;

import com.supportflow.dto.CreateAgentRequest;
import com.supportflow.dto.RegisterRequest;
import com.supportflow.dto.UserSummaryDto;
import com.supportflow.entity.Role;
import com.supportflow.entity.RoleName;
import com.supportflow.entity.User;
import com.supportflow.exception.ConflictException;
import com.supportflow.exception.ResourceNotFoundException;
import com.supportflow.repository.RoleRepository;
import com.supportflow.repository.UserRepository;
import com.supportflow.websocket.WebSocketSessionRegistry;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.socket.CloseStatus;

import java.util.List;
import java.util.Set;

@Service
public class UserService {

    private static final String[] AVATAR_PALETTE = {
            "#4F46E5", "#0EA5E9", "#10B981", "#F59E0B", "#EC4899", "#8B5CF6", "#14B8A6", "#EF4444"
    };

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final PresenceService presenceService;
    private final WebSocketSessionRegistry sessionRegistry;

    public UserService(UserRepository userRepository,
                       RoleRepository roleRepository,
                       PasswordEncoder passwordEncoder,
                       PresenceService presenceService,
                       WebSocketSessionRegistry sessionRegistry) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.presenceService = presenceService;
        this.sessionRegistry = sessionRegistry;
    }

    @Transactional(readOnly = true)
    public User getByUsername(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng: " + username));
    }

    /**
     * Self-registration ALWAYS assigns ROLE_CUSTOMER. Users can never elevate to AGENT or ADMIN.
     */
    @Transactional
    public UserSummaryDto registerCustomer(RegisterRequest req) {
        String username = req.username().trim().toLowerCase();
        String email = req.email().trim().toLowerCase();

        if (userRepository.existsByUsername(username)) {
            throw new ConflictException("Tên đăng nhập đã được sử dụng.");
        }
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("Email đã được đăng ký.");
        }

        Role customerRole = roleRepository.findByName(RoleName.ROLE_CUSTOMER)
                .orElseThrow(() -> new IllegalStateException("ROLE_CUSTOMER chưa được khởi tạo."));

        User user = new User();
        user.setUsername(username);
        user.setEmail(email);
        user.setFullName(req.fullName().trim());
        user.setPhone(req.phone() != null ? req.phone().trim() : null);
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setAvatarColor(pickColor(username));
        user.setRoles(Set.of(customerRole));
        user.setActive(true);

        User saved = userRepository.save(user);
        return UserSummaryDto.from(saved, false);
    }

    @Transactional
    public UserSummaryDto createAgent(CreateAgentRequest req) {
        String username = req.username().trim().toLowerCase();
        String email = req.email().trim().toLowerCase();

        if (userRepository.existsByUsername(username)) {
            throw new ConflictException("Tên đăng nhập nhân viên đã tồn tại.");
        }
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("Email nhân viên đã tồn tại.");
        }

        Role agentRole = roleRepository.findByName(RoleName.ROLE_AGENT)
                .orElseThrow(() -> new IllegalStateException("ROLE_AGENT chưa được khởi tạo."));

        User user = new User();
        user.setUsername(username);
        user.setEmail(email);
        user.setFullName(req.fullName().trim());
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setAvatarColor(pickColor(username));
        user.setRoles(Set.of(agentRole));
        user.setActive(true);

        User saved = userRepository.save(user);
        return UserSummaryDto.from(saved, false);
    }

    @Transactional
    public UserSummaryDto toggleUserActive(Long userId, boolean active) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng."));
        user.setActive(active);
        User saved = userRepository.save(user);
        if (!active) {
            // Immediately terminate all active WebSocket connections for the locked account
            sessionRegistry.closeAllForUser(saved.getUsername(),
                    new CloseStatus(CloseStatus.POLICY_VIOLATION.getCode(), "Account locked"));
        }
        return UserSummaryDto.from(saved, presenceService.isOnline(saved.getUsername()));
    }

    @Transactional(readOnly = true)
    public List<UserSummaryDto> listAgents() {
        return userRepository.findAllByRole(RoleName.ROLE_AGENT).stream()
                .map(u -> UserSummaryDto.from(u, presenceService.isOnline(u.getUsername())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<UserSummaryDto> listCustomers() {
        return userRepository.findAllByRole(RoleName.ROLE_CUSTOMER).stream()
                .map(u -> UserSummaryDto.from(u, presenceService.isOnline(u.getUsername())))
                .toList();
    }

    private String pickColor(String seed) {
        int idx = Math.abs(seed.hashCode()) % AVATAR_PALETTE.length;
        return AVATAR_PALETTE[idx];
    }
}
