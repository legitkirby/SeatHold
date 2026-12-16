package com.seathold.user.service;

import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Local, deterministic replies backed by the same MySQL records as the SeatHold website. */
@Service
public class RuleAssistant {
    private final JdbcTemplate db;

    public RuleAssistant(JdbcTemplate db) {
        this.db = db;
    }

    public String reply(long userId, String text) {
        String q = text.toLowerCase(Locale.ROOT);
        boolean zh = q.matches(".*[\\u4e00-\\u9fff].*");
        String trimmed = q.trim();
        if (Set.of("hi", "hello", "hey", "你好", "您好", "嗨").contains(trimmed)
                || trimmed.startsWith("hello ") || trimmed.startsWith("hey ") || trimmed.startsWith("hi ")) {
            return zh ? "你好！我可以帮你查找近期活动、查看收藏和订单，并说明候补队列与活动提醒。"
                    : "Hi! I can help you find upcoming events, check your favorites or bookings, and explain waitlists and alerts.";
        }
        if (has(q, "waitlist", "wait list", "queue", "排队", "候补", "队列")) return waitlists(userId, zh);
        if (has(q, "favorite", "favourite", "saved", "收藏", "喜欢")) return favorites(userId, zh);
        if (has(q, "alert", "notification", "通知", "提醒")) return alertsAndNotifications(userId, zh);
        if (has(q, "booking", "bookings", "order", "ticket", "tickets", "reservation", "我的订单", "我的票", "预订")) return bookings(userId, zh);
        if (has(q, "event", "events", "recommend", "suggest", "concert", "show", "music", "sport", "festival", "活动", "推荐", "演出", "音乐", "体育", "赛事")) return recommendations(userId, zh);
        return zh ? "我可以帮你查找近期活动、查看收藏和订单，或了解候补队列与活动提醒。预订等账户操作请使用 SeatHold 对应页面。"
                : "I can help with upcoming events, your favorites, bookings, waitlists, and alerts. For account changes or booking actions, use the matching SeatHold page.";
    }

    private String recommendations(long userId, boolean zh) {
        List<Map<String, Object>> rows;
        try {
            rows = db.queryForList("SELECT e.id,e.name,e.category,e.city,e.start_time,e.price,"
                    + "(SELECT COUNT(*) FROM seathold_event.t_seat s WHERE s.event_id=e.id AND s.status='SOLD') sold,"
                    + "(SELECT COUNT(*) FROM t_favorite f WHERE f.event_id=e.id) favorites "
                    + "FROM seathold_event.t_event e WHERE e.status='ON_SALE' AND e.start_time>NOW() "
                    + "ORDER BY e.start_time LIMIT 100");
        } catch (DataAccessException ex) {
            return zh ? "现在无法读取活动列表，请稍后再试探索页面。" : "I can't read the event catalog right now. Please try the Explore page again shortly.";
        }
        if (rows.isEmpty()) return zh ? "目前没有正在售票的近期活动，请稍后再查看探索页面。" : "There are no upcoming events on sale right now. Check Explore again later.";

        Set<String> interests;
        try {
            interests = Set.copyOf(db.queryForList("SELECT interest FROM t_user_interest WHERE user_id=?", String.class, userId));
        } catch (DataAccessException ex) {
            interests = Set.of();
        }
        Set<String> savedCategories;
        try {
            savedCategories = Set.copyOf(db.queryForList("SELECT DISTINCT e.category FROM t_favorite f "
                    + "JOIN seathold_event.t_event e ON e.id=f.event_id WHERE f.user_id=? AND e.category IS NOT NULL", String.class, userId));
        } catch (DataAccessException ex) {
            savedCategories = Set.of();
        }
        Set<String> selectedInterests = interests;
        Set<String> selectedSavedCategories = savedCategories;
        rows.sort((a, b) -> Integer.compare(score(b, selectedInterests, selectedSavedCategories),
                score(a, selectedInterests, selectedSavedCategories)));
        StringBuilder out = new StringBuilder(zh
                ? (interests.isEmpty() && savedCategories.isEmpty() ? "SeatHold 热门近期活动：\n" : "根据你的兴趣和收藏推荐：\n")
                : (interests.isEmpty() && savedCategories.isEmpty() ? "Popular upcoming events from SeatHold:\n" : "Upcoming picks based on your interests and saved events:\n"));
        rows.stream().limit(3).forEach(event -> out.append("• ").append(event.get("name"))
                .append(" — ").append(event.get("category"))
                .append(event.get("city") == null ? "" : (zh ? " · " : " in ") + event.get("city"))
                .append(" · ").append(event.get("start_time"))
                .append(zh ? " · 起价 ￥" : " · from $").append(event.get("price"))
                .append(zh ? " · 活动编号 " : " · event #").append(event.get("id")).append('\n'));
        return out.toString().trim();
    }

    private int score(Map<String, Object> e, Set<String> interests, Set<String> savedCategories) {
        String category = String.valueOf(e.get("category"));
        int score = ((Number) e.get("sold")).intValue() + 2 * ((Number) e.get("favorites")).intValue();
        if (interests.contains(interestFor(category))) score += 100;
        if (savedCategories.contains(category)) score += 40;
        return score;
    }

    private String interestFor(String category) {
        if (category == null) return "";
        return switch (category.toLowerCase(Locale.ROOT)) {
            case "concert", "live" -> "Music";
            case "football", "basketball", "tennis", "motorsport", "esports", "boxing", "volleyball" -> "Sports";
            case "theatre", "comedy", "cultural" -> "Theatre";
            case "festival" -> "Festivals";
            case "technology" -> "Technology";
            default -> "";
        };
    }

    private String favorites(long userId, boolean zh) {
        try {
            List<Map<String, Object>> rows = db.queryForList("SELECT e.name,e.category,e.city FROM t_favorite f "
                    + "JOIN seathold_event.t_event e ON e.id=f.event_id WHERE f.user_id=? ORDER BY f.created_at DESC LIMIT 5", userId);
            if (rows.isEmpty()) return zh ? "你还没有收藏活动。浏览活动并点按爱心即可收藏。" : "You haven't saved any events yet. Browse events and tap the heart to add a favorite.";
            return (zh ? "你收藏的活动：\n" : "Your saved events:\n") + rows.stream().map(e -> "• " + e.get("name") + " — " + e.get("category")
                    + (e.get("city") == null ? "" : (zh ? " · " : " in ") + e.get("city"))).reduce((a, b) -> a + "\n" + b).orElse("");
        } catch (DataAccessException ex) {
            return zh ? "现在无法读取收藏，请稍后打开收藏页面重试。" : "I can't load your favorites right now. Open the Favorites page to try again.";
        }
    }

    private String bookings(long userId, boolean zh) {
        try {
            List<Map<String, Object>> rows = db.queryForList("SELECT e.name,o.status,o.total,o.deadline FROM seathold_order.t_order o "
                    + "JOIN seathold_event.t_event e ON e.id=o.event_id WHERE o.user_id=? ORDER BY o.id DESC LIMIT 5", userId);
            if (rows.isEmpty()) return zh ? "暂时没有查到你的订单，请打开我的票券查看。" : "I don't see any bookings for your account yet. Open My Tickets to review your orders.";
            return (zh ? "你的近期订单：\n" : "Your recent bookings:\n") + rows.stream().map(o -> "• " + o.get("name") + " — " + o.get("status")
                    + " · $" + o.get("total")).reduce((a, b) -> a + "\n" + b).orElse("");
        } catch (DataAccessException ex) {
            return zh ? "现在无法读取订单，请稍后打开我的票券重试。" : "I can't load your bookings right now. Open My Tickets to try again.";
        }
    }

    private String waitlists(long userId, boolean zh) {
        try {
            List<Map<String, Object>> rows = db.queryForList("SELECT e.name,w.status,w.seat_id FROM seathold_order.t_waitlist w "
                    + "JOIN seathold_event.t_event e ON e.id=w.event_id WHERE w.user_id=? AND w.status IN ('WAITING','OFFERED') "
                    + "ORDER BY w.created_at DESC LIMIT 5", userId);
            if (rows.isEmpty()) return zh ? "你目前没有加入活动候补队列。打开活动座位图，可为已售罄座位加入候补。" : "You aren't currently on an event waitlist. Open an event's seat map and join the waitlist for a full seat.";
            return (zh ? "你的候补队列：\n" : "Your active waitlists:\n") + rows.stream().map(w -> "• " + w.get("name") + (zh ? " — 座位 " : " — seat ") + w.get("seat_id")
                    + " · " + w.get("status")).reduce((a, b) -> a + "\n" + b).orElse("");
        } catch (DataAccessException ex) {
            return zh ? "现在无法读取候补队列，请稍后打开我的候补重试。" : "I can't load your waitlists right now. Open My Waitlists to try again.";
        }
    }

    private String alertsAndNotifications(long userId, boolean zh) {
        try {
            List<Map<String, Object>> alerts = db.queryForList("SELECT e.name,a.availability_below,a.max_price FROM t_event_alert a "
                    + "JOIN seathold_event.t_event e ON e.id=a.event_id WHERE a.user_id=? AND a.active=TRUE ORDER BY a.created_at DESC LIMIT 4", userId);
            List<Map<String, Object>> notices = db.queryForList("SELECT title,message FROM t_notification "
                    + "WHERE user_id=? ORDER BY created_at DESC LIMIT 3", userId);
            StringBuilder out = new StringBuilder();
            if (alerts.isEmpty()) out.append(zh ? "你没有启用中的活动提醒。" : "You have no active event alerts. ");
            else {
                out.append(zh ? "启用中的提醒：\n" : "Your active alerts:\n");
                alerts.forEach(a -> out.append("• ").append(a.get("name")).append(" — ")
                        .append(a.get("availability_below") == null ? "" : (zh ? "少于 " : "fewer than ") + a.get("availability_below") + (zh ? " 个座位；" : " seats; "))
                        .append(a.get("max_price") == null ? "" : (zh ? "票价低于 ￥" : "price under $") + a.get("max_price")).append('\n'));
            }
            if (!notices.isEmpty()) {
                out.append(zh ? "近期通知：\n" : "Recent notifications:\n");
                notices.forEach(n -> out.append("• ").append(n.get("title")).append(" — ").append(n.get("message")).append('\n'));
            }
            return out.toString().trim();
        } catch (DataAccessException ex) {
            return zh ? "现在无法读取提醒，请稍后打开通知或活动提醒页面重试。" : "I can't load your alerts right now. Open Notifications or Event Alerts to try again.";
        }
    }

    private boolean has(String q, String... words) {
        for (String word : words) if (q.contains(word)) return true;
        return false;
    }
}
