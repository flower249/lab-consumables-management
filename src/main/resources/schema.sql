CREATE TABLE IF NOT EXISTS accounts (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 username VARCHAR(40) NOT NULL UNIQUE,
 password_hash VARCHAR(100) NOT NULL,
 role VARCHAR(10) NOT NULL CHECK (role IN ('ADMIN','STUDENT'))
);
CREATE TABLE IF NOT EXISTS items (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 name VARCHAR(80) NOT NULL UNIQUE,
 category VARCHAR(40) NOT NULL,
 unit VARCHAR(16) NOT NULL,
 stock INT NOT NULL DEFAULT 0 CHECK (stock >= 0)
);
CREATE TABLE IF NOT EXISTS requests (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 item_id BIGINT NOT NULL,
 applicant_id BIGINT NOT NULL,
 quantity INT NOT NULL CHECK (quantity > 0),
 purpose VARCHAR(250) NOT NULL,
 status VARCHAR(12) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','APPROVED','REJECTED')),
 reason VARCHAR(250),
 reviewer_id BIGINT,
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 reviewed_at TIMESTAMP NULL DEFAULT NULL,
 INDEX idx_requests_applicant (applicant_id,id),
 INDEX idx_requests_status (status,id),
 FOREIGN KEY (item_id) REFERENCES items(id),
 FOREIGN KEY (applicant_id) REFERENCES accounts(id),
 FOREIGN KEY (reviewer_id) REFERENCES accounts(id)
);
CREATE TABLE IF NOT EXISTS movements (
 id BIGINT AUTO_INCREMENT PRIMARY KEY,
 item_id BIGINT NOT NULL,
 operator_id BIGINT NOT NULL,
 request_id BIGINT UNIQUE,
 delta INT NOT NULL CHECK (delta <> 0),
 balance INT NOT NULL CHECK (balance >= 0),
 created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY (item_id) REFERENCES items(id),
 FOREIGN KEY (operator_id) REFERENCES accounts(id),
 FOREIGN KEY (request_id) REFERENCES requests(id)
);
