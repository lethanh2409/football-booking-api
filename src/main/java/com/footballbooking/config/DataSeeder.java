package com.footballbooking.config;

import com.footballbooking.field.Field;
import com.footballbooking.field.FieldRepository;
import com.footballbooking.field.FieldType;
import com.footballbooking.user.Role;
import com.footballbooking.user.User;
import com.footballbooking.user.UserRepository;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Inserts demo accounts and fields on an empty database, so the app is usable right away. */
@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(name = "app.seed-data", havingValue = "true")
public class DataSeeder implements ApplicationRunner {

    private final UserRepository userRepository;
    private final FieldRepository fieldRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (userRepository.count() > 0) {
            return;
        }
        User owner = user("owner@demo.vn", "Chủ sân Demo", "0900000001", Role.OWNER);
        user("player@demo.vn", "Người chơi Demo", "0900000002", Role.PLAYER);

        field(owner, "Sân bóng Cầu Giấy", "123 Xuân Thuỷ", "Cầu Giấy", FieldType.FIVE_A_SIDE, 300_000, 6, 23,
                "Cỏ nhân tạo mới, có đèn đêm, gửi xe miễn phí");
        field(owner, "Sân Mỹ Đình 7", "45 Lê Đức Thọ", "Nam Từ Liêm", FieldType.SEVEN_A_SIDE, 600_000, 6, 22,
                "Sân 7 người, có phòng thay đồ và nước uống");
        field(owner, "Sân Thanh Xuân", "88 Nguyễn Trãi", "Thanh Xuân", FieldType.FIVE_A_SIDE, 250_000, 7, 23,
                "Giá rẻ, gần trường đại học");
        field(owner, "Sân Hoàng Mai 11", "10 Tam Trinh", "Hoàng Mai", FieldType.ELEVEN_A_SIDE, 1_500_000, 6, 21,
                "Sân 11 người tiêu chuẩn, có khán đài nhỏ");
        log.info("Seeded demo data: owner@demo.vn / player@demo.vn, password 123456");
    }

    private User user(String email, String name, String phone, Role role) {
        User u = new User();
        u.setEmail(email);
        u.setFullName(name);
        u.setPhone(phone);
        u.setRole(role);
        u.setPasswordHash(passwordEncoder.encode("123456"));
        return userRepository.save(u);
    }

    private void field(User owner, String name, String address, String district, FieldType type, long price,
                       int open, int close, String description) {
        Field f = new Field();
        f.setOwner(owner);
        f.setName(name);
        f.setAddress(address);
        f.setDistrict(district);
        f.setFieldType(type);
        f.setPricePerHour(BigDecimal.valueOf(price));
        f.setOpenHour((short) open);
        f.setCloseHour((short) close);
        f.setDescription(description);
        fieldRepository.save(f);
    }
}
