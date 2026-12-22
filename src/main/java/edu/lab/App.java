package edu.lab;

import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@SpringBootApplication
public class App {
    public static void main(String[] args) {
        SpringApplication.run(App.class, args);
    }

    @Bean
    BCryptPasswordEncoder passwords() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    ApplicationRunner provisionAccounts(JdbcTemplate db, BCryptPasswordEncoder passwords, Environment env) {
        return args -> {
            provision(db, passwords, "admin", "ADMIN", env.getProperty("LAB_ADMIN_PASSWORD"));
            provision(db, passwords, "student", "STUDENT", env.getProperty("LAB_STUDENT_PASSWORD"));
        };
    }

    private void provision(JdbcTemplate db, BCryptPasswordEncoder passwords, String username,
                           String role, String password) {
        if (password == null || db.queryForObject(
                "SELECT COUNT(*) FROM accounts WHERE username=?", Integer.class, username) > 0) {
            return;
        }
        int size = password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        if (size < 12 || size > 72) {
            throw new IllegalArgumentException("Initial account passwords must be 12–72 UTF-8 bytes");
        }
        db.update("INSERT INTO accounts(username,password_hash,role) VALUES(?,?,?)",
                username, passwords.encode(password), role);
    }
}
