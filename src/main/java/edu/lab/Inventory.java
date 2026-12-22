package edu.lab;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class Inventory {
    private final JdbcTemplate db;

    Inventory(JdbcTemplate db) {
        this.db = db;
    }

    void requireItem(long item) {
        if (db.queryForObject("SELECT COUNT(*) FROM items WHERE id=?", Integer.class, item) == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "耗材不存在");
        }
    }

    @Transactional
    public void receive(long item, int quantity, long operator) {
        requireItem(item);
        int changed = db.update("UPDATE items SET stock=stock+? WHERE id=? AND stock<=?",
                quantity, item, Integer.MAX_VALUE - quantity);
        if (changed == 0) {
            throw conflict("库存数量超出上限");
        }
        record(item, operator, null, quantity);
    }

    @Transactional
    public void review(long id, boolean approved, String reason, long operator) {
        var rows = db.queryForList("""
                SELECT item_id,quantity,status FROM requests WHERE id=? FOR UPDATE
                """, id);
        if (rows.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "申请不存在");
        }
        var row = rows.getFirst();
        if (!"PENDING".equals(row.get("status"))) {
            throw conflict("申请已审核");
        }
        if (approved) {
            long item = ((Number) row.get("item_id")).longValue();
            int quantity = ((Number) row.get("quantity")).intValue();
            if (db.update("UPDATE items SET stock=stock-? WHERE id=? AND stock>=?",
                    quantity, item, quantity) == 0) {
                throw conflict("当前库存不足，申请仍为待审核");
            }
            record(item, operator, id, -quantity);
        }
        db.update("""
                UPDATE requests SET status=?,reason=?,reviewer_id=?,reviewed_at=CURRENT_TIMESTAMP
                WHERE id=?
                """, approved ? "APPROVED" : "REJECTED", reason, operator, id);
    }

    private void record(long item, long operator, Long request, int delta) {
        db.update("""
                INSERT INTO movements(item_id,operator_id,request_id,delta,balance)
                SELECT id,?,?,?,stock FROM items WHERE id=?
                """, operator, request, delta, item);
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
