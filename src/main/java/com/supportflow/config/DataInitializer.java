package com.supportflow.config;

import com.supportflow.entity.*;
import com.supportflow.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Set;

/**
 * Idempotent seed data initializer for local demos and testing.
 * Never duplicates rows across application restarts.
 */
@Component
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final QuickReplyRepository quickReplyRepository;
    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final RatingRepository ratingRepository;
    private final PasswordEncoder passwordEncoder;
    private final AppProperties appProperties;

    public DataInitializer(RoleRepository roleRepository,
                           UserRepository userRepository,
                           QuickReplyRepository quickReplyRepository,
                           ConversationRepository conversationRepository,
                           MessageRepository messageRepository,
                           RatingRepository ratingRepository,
                           PasswordEncoder passwordEncoder,
                           AppProperties appProperties) {
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
        this.quickReplyRepository = quickReplyRepository;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.ratingRepository = ratingRepository;
        this.passwordEncoder = passwordEncoder;
        this.appProperties = appProperties;
    }

    @Override
    @Transactional
    public void run(String... args) {
        Role customerRole = ensureRole(RoleName.ROLE_CUSTOMER);
        Role agentRole = ensureRole(RoleName.ROLE_AGENT);
        Role adminRole = ensureRole(RoleName.ROLE_ADMIN);

        if (!appProperties.getSeed().isDemoData()) {
            return;
        }

        User admin = ensureUser("admin", "admin@supportflow.local", "Admin SupportFlow", "#0F172A", "0900000001", "admin123", Set.of(adminRole));
        User agent1 = ensureUser("agent1", "agent1@supportflow.local", "Minh Anh (CSKH)", "#4F46E5", "0901234567", "agent123", Set.of(agentRole));
        ensureUser("agent2", "agent2@supportflow.local", "Hoàng Nam (CSKH)", "#0EA5E9", "0902345678", "agent123", Set.of(agentRole));
        User customer1 = ensureUser("customer1", "lan@example.com", "Nguyễn Lan", "#10B981", "0912345678", "customer123", Set.of(customerRole));
        User customer2 = ensureUser("customer2", "tuan@example.com", "Trần Tuấn", "#F59E0B", "0987654321", "customer123", Set.of(customerRole));

        seedQuickReplies();

        if (conversationRepository.count() == 0) {
            seedDemoConversations(customer1, customer2, agent1);
            log.info("Seeded initial demo conversations and messages.");
        }
        log.info("SupportFlow seed check completed (admin={}, totalUsers={})", admin.getUsername(), userRepository.count());
    }

    private Role ensureRole(RoleName roleName) {
        return roleRepository.findByName(roleName).orElseGet(() -> roleRepository.save(new Role(roleName)));
    }

    private User ensureUser(String username, String email, String fullName, String color, String phone, String rawPassword, Set<Role> roles) {
        return userRepository.findByUsername(username).orElseGet(() -> {
            User u = new User();
            u.setUsername(username);
            u.setEmail(email);
            u.setFullName(fullName);
            u.setAvatarColor(color);
            u.setPhone(phone);
            u.setPasswordHash(passwordEncoder.encode(rawPassword));
            u.setRoles(roles);
            u.setActive(true);
            return userRepository.save(u);
        });
    }

    private void seedQuickReplies() {
        createQuickReply("/chao", "Lời chào mở đầu",
                "Chào bạn! Cảm ơn bạn đã liên hệ với SupportFlow. Mình có thể hỗ trợ gì cho bạn hôm nay?", "Chào hỏi");
        createQuickReply("/donhang", "Kiểm tra đơn hàng",
                "Mình đã tiếp nhận mã đơn hàng của bạn và đang kiểm tra trên hệ thống. Bạn vui lòng đợi trong giây lát nhé.", "Đơn hàng");
        createQuickReply("/doitra", "Chính sách đổi trả",
                "Sản phẩm được đổi trả miễn phí trong vòng 14 ngày nếu còn nguyên tem mác và hóa đơn mua hàng.", "Chính sách");
        createQuickReply("/giaohang", "Thời gian giao hàng",
                "Đơn hàng nội thành TP.HCM giao trong 1-2 ngày làm việc, ngoại tỉnh từ 3-5 ngày làm việc.", "Vận chuyển");
        createQuickReply("/camon", "Kết thúc hỗ trợ",
                "Cảm ơn bạn đã sử dụng dịch vụ của SupportFlow! Nếu cần thêm hỗ trợ, đừng ngần ngại nhắn lại cho mình nhé.", "Kết thúc");
    }

    private void createQuickReply(String shortcut, String title, String content, String category) {
        if (!quickReplyRepository.existsByShortcut(shortcut)) {
            QuickReply qr = new QuickReply();
            qr.setShortcut(shortcut);
            qr.setTitle(title);
            qr.setContent(content);
            qr.setCategory(category);
            qr.setActive(true);
            quickReplyRepository.save(qr);
        }
    }

    private void seedDemoConversations(User customer1, User customer2, User agent1) {
        Instant now = Instant.now();

        // 1. CLOSED & rated conversation for realistic analytics
        Conversation closedConv = new Conversation();
        closedConv.setCustomer(customer1);
        closedConv.setAgent(agent1);
        closedConv.setSubject("Tư vấn bảo hành tai nghe Studio Pro");
        closedConv.setOrderCode("#DH0988");
        closedConv.setStatus(ConversationStatus.CLOSED);
        closedConv.setCreatedAt(now.minus(3, ChronoUnit.HOURS));
        closedConv.setAcceptedAt(now.minus(178, ChronoUnit.MINUTES));
        closedConv.setFirstAgentReplyAt(now.minus(177, ChronoUnit.MINUTES));
        closedConv.setClosedAt(now.minus(165, ChronoUnit.MINUTES));
        closedConv.setClosedBy(agent1);
        closedConv.setLastMessageAt(now.minus(165, ChronoUnit.MINUTES));
        closedConv.setLastMessagePreview("Cảm ơn bạn rất nhiều, mình đã nhận được thông tin!");
        closedConv = conversationRepository.save(closedConv);

        saveSeedMessage(closedConv, customer1, "seed-c1-1",
                "Chào shop, tai nghe Studio Pro của mình được bảo hành bao lâu ạ?", MessageType.TEXT, MessageStatus.READ,
                now.minus(179, ChronoUnit.MINUTES));
        saveSeedMessage(closedConv, agent1, "seed-c1-sys",
                "Nhân viên Minh Anh (CSKH) đã tham gia hỗ trợ cuộc hội thoại.", MessageType.SYSTEM, MessageStatus.READ,
                now.minus(178, ChronoUnit.MINUTES));
        saveSeedMessage(closedConv, agent1, "seed-c1-2",
                "Chào bạn Nguyễn Lan, dòng Studio Pro được bảo hành chính hãng 12 tháng đổi mới trong 30 ngày đầu nếu có lỗi kỹ thuật nhé.", MessageType.TEXT, MessageStatus.READ,
                now.minus(177, ChronoUnit.MINUTES));
        saveSeedMessage(closedConv, customer1, "seed-c1-3",
                "Cảm ơn bạn rất nhiều, mình đã nhận được thông tin!", MessageType.TEXT, MessageStatus.READ,
                now.minus(175, ChronoUnit.MINUTES));

        Rating rating = new Rating();
        rating.setConversation(closedConv);
        rating.setCustomer(customer1);
        rating.setAgent(agent1);
        rating.setScore(5);
        rating.setComment("Nhân viên hỗ trợ rất nhanh và nhiệt tình!");
        ratingRepository.save(rating);

        // 2. WAITING conversation ready for agent to accept in demo
        Conversation waitingConv = new Conversation();
        waitingConv.setCustomer(customer2);
        waitingConv.setSubject("Kiểm tra tình trạng đơn hàng #DH1024");
        waitingConv.setOrderCode("#DH1024");
        waitingConv.setStatus(ConversationStatus.WAITING);
        waitingConv.setCreatedAt(now.minus(8, ChronoUnit.MINUTES));
        waitingConv.setLastMessageAt(now.minus(8, ChronoUnit.MINUTES));
        waitingConv.setLastMessagePreview("Chào bạn, mình muốn kiểm tra tình trạng đơn hàng #DH1024.");
        waitingConv.setUnreadAgentCount(1);
        waitingConv = conversationRepository.save(waitingConv);

        saveSeedMessage(waitingConv, customer2, "seed-c2-1",
                "Chào bạn, mình muốn kiểm tra tình trạng đơn hàng #DH1024.", MessageType.TEXT, MessageStatus.SAVED,
                now.minus(8, ChronoUnit.MINUTES));
    }

    private void saveSeedMessage(Conversation conv, User sender, String clientMsgId, String content,
                                 MessageType type, MessageStatus status, Instant createdAt) {
        Message m = new Message();
        m.setConversation(conv);
        m.setSender(sender);
        m.setClientMessageId(clientMsgId);
        m.setContent(content);
        m.setMessageType(type);
        m.setStatus(status);
        m.setCreatedAt(createdAt);
        if (status == MessageStatus.READ) {
            m.setReadAt(createdAt.plusSeconds(30));
        }
        messageRepository.save(m);
    }
}
