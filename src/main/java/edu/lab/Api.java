package edu.lab;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class Api {
    private static final String CATEGORY_KEY = "lab:consumables:v1:categories";
    private final JdbcTemplate db;
    private final Inventory inventory;
    private final StringRedisTemplate redis;
    private final BCryptPasswordEncoder passwords;
    private final String dummyHash;

    Api(JdbcTemplate db, Inventory inventory, StringRedisTemplate redis, BCryptPasswordEncoder passwords) {
        this.db = db;
        this.inventory = inventory;
        this.redis = redis;
        this.passwords = passwords;
        this.dummyHash = passwords.encode(java.util.UUID.randomUUID().toString());
    }

    record Login(String username, String password) {}
    record User(long id, String username, String role) {}
    record Item(String name, String category, String unit) {}
    record Quantity(Integer quantity) {}
    record Application(Long itemId, Integer quantity, String purpose) {}
    record Decision(Boolean approved, String reason) {}

    @PostMapping("/login")
    User login(@RequestBody Login input, HttpServletRequest request) {
        String username = required(input.username(), 40, "账号");
        if (input.password() == null || input.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw error(HttpStatus.UNAUTHORIZED, "账号或密码错误");
        }
        var rows = db.queryForList("SELECT id,username,password_hash,role FROM accounts WHERE username=?", username);
        String hash = rows.isEmpty() ? dummyHash : (String) rows.getFirst().get("password_hash");
        if (!passwords.matches(input.password(), hash) || rows.isEmpty()) {
            throw error(HttpStatus.UNAUTHORIZED, "账号或密码错误");
        }
        var row = rows.getFirst();
        User user = new User(((Number) row.get("id")).longValue(), (String) row.get("username"), (String) row.get("role"));
        var previous = request.getSession(false);
        if (previous != null) {
            previous.invalidate();
        }
        request.getSession().setAttribute("user", user);
        return user;
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(HttpServletRequest request) {
        user(request);
        request.getSession(false).invalidate();
    }

    @GetMapping("/me")
    User me(HttpServletRequest request) {
        return user(request);
    }

    @GetMapping("/items")
    List<Map<String, Object>> items(HttpServletRequest request) {
        user(request);
        return db.queryForList("SELECT id,name,category,unit,stock FROM items ORDER BY name,id");
    }

    @GetMapping("/categories")
    List<String> categories(HttpServletRequest request) {
        user(request);
        try {
            String value = redis.opsForValue().get(CATEGORY_KEY);
            if (value != null) {
                return value.isEmpty() ? List.of() : List.of(value.split("\\n"));
            }
        } catch (DataAccessException ignored) {
            return categoriesFromDb();
        }
        List<String> values = categoriesFromDb();
        try {
            redis.opsForValue().set(CATEGORY_KEY, String.join("\n", values), Duration.ofSeconds(30));
        } catch (DataAccessException ignored) {
            // Category lookup remains available through MySQL.
        }
        return values;
    }

    private List<String> categoriesFromDb() {
        return db.queryForList("SELECT DISTINCT category FROM items ORDER BY category", String.class);
    }

    @PostMapping("/admin/items")
    @ResponseStatus(HttpStatus.CREATED)
    void addItem(@RequestBody Item input, HttpServletRequest request) {
        admin(request);
        String category = required(input.category(), 40, "分类");
        if (category.contains("\n") || category.contains("\r")) {
            throw error(HttpStatus.BAD_REQUEST, "分类必须为单行");
        }
        db.update("INSERT INTO items(name,category,unit) VALUES(?,?,?)",
                required(input.name(), 80, "名称"), category, required(input.unit(), 16, "单位"));
        try {
            redis.delete(CATEGORY_KEY);
        } catch (DataAccessException ignored) {
            // Any existing cache entry expires after 30 seconds.
        }
    }

    @PostMapping("/admin/items/{id}/receive")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void receive(@PathVariable long id, @RequestBody Quantity input, HttpServletRequest request) {
        inventory.receive(id, positive(input.quantity()), admin(request).id());
    }

    @PostMapping("/requests")
    @ResponseStatus(HttpStatus.CREATED)
    void apply(@RequestBody Application input, HttpServletRequest request) {
        User user = user(request);
        if (!"STUDENT".equals(user.role())) {
            throw error(HttpStatus.FORBIDDEN, "仅申领人可以提交申请");
        }
        if (input.itemId() == null) {
            throw error(HttpStatus.BAD_REQUEST, "请选择耗材");
        }
        inventory.requireItem(input.itemId());
        db.update("INSERT INTO requests(item_id,applicant_id,quantity,purpose) VALUES(?,?,?,?)",
                input.itemId(), user.id(), positive(input.quantity()), required(input.purpose(), 250, "用途"));
    }

    @GetMapping("/requests")
    List<Map<String, Object>> requests(HttpServletRequest request) {
        User user = user(request);
        String query = """
                SELECT r.id,i.name,i.unit,a.username AS applicant,r.quantity,r.purpose,r.status,
                       r.reason,r.created_at,r.reviewed_at
                FROM requests r JOIN items i ON i.id=r.item_id JOIN accounts a ON a.id=r.applicant_id
                """;
        if ("ADMIN".equals(user.role())) {
            return db.queryForList(query + "ORDER BY r.status='PENDING' DESC,r.id DESC");
        }
        return db.queryForList(query + "WHERE r.applicant_id=? ORDER BY r.id DESC", user.id());
    }

    @PostMapping("/admin/requests/{id}/review")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void review(@PathVariable long id, @RequestBody Decision input, HttpServletRequest request) {
        User admin = admin(request);
        if (input.approved() == null) {
            throw error(HttpStatus.BAD_REQUEST, "请选择审核结果");
        }
        String reason = input.approved() ? null : required(input.reason(), 250, "驳回原因");
        inventory.review(id, input.approved(), reason, admin.id());
    }

    @GetMapping("/admin/movements")
    List<Map<String, Object>> movements(HttpServletRequest request) {
        admin(request);
        return db.queryForList("""
                SELECT m.id,i.name,i.unit,a.username AS operator,m.request_id,m.delta,m.balance,m.created_at
                FROM movements m JOIN items i ON i.id=m.item_id JOIN accounts a ON a.id=m.operator_id
                ORDER BY m.id DESC
                """);
    }

    private User user(HttpServletRequest request) {
        var session = request.getSession(false);
        if (session == null || !(session.getAttribute("user") instanceof User user)) {
            throw error(HttpStatus.UNAUTHORIZED, "请先登录");
        }
        return user;
    }

    private User admin(HttpServletRequest request) {
        User user = user(request);
        if (!"ADMIN".equals(user.role())) {
            throw error(HttpStatus.FORBIDDEN, "仅管理员可执行此操作");
        }
        return user;
    }

    private int positive(Integer value) {
        if (value == null || value < 1 || value > 1000000) {
            throw error(HttpStatus.BAD_REQUEST, "数量须为 1 至 1000000 的整数");
        }
        return value;
    }

    private String required(String value, int length, String label) {
        if (value == null || value.isBlank() || value.strip().length() > length) {
            throw error(HttpStatus.BAD_REQUEST, label + "不能为空或超过 " + length + " 字");
        }
        return value.strip();
    }

    private ResponseStatusException error(HttpStatus status, String message) {
        return new ResponseStatusException(status, message);
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<Map<String, String>> status(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).body(Map.of("message", error.getReason()));
    }

    @ExceptionHandler(DuplicateKeyException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    Map<String, String> duplicate() {
        return Map.of("message", "耗材名称已存在");
    }
}
