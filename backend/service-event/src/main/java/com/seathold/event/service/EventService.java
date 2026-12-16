package com.seathold.event.service;

import com.seathold.event.dto.HoldSeatsRequest;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashSet;
import java.util.Set;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.seathold.common.BusinessException;
import com.seathold.common.ErrorCode;
import com.seathold.event.dto.CreateEventRequest;
import com.seathold.event.dto.PageResult;
import com.seathold.event.dto.SeatView;
import com.seathold.event.entity.Event;
import com.seathold.event.entity.Seat;
import com.seathold.event.mapper.EventMapper;
import com.seathold.event.mapper.SeatMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.util.StringUtils;
import java.util.List;

@Service
public class EventService {
    private final EventMapper eventMapper;
    private final SeatMapper seatMapper;

    public EventService(EventMapper eventMapper, SeatMapper seatMapper) {
        this.eventMapper = eventMapper;
        this.seatMapper = seatMapper;
    }

    // Event + all its seats are saved together, or not at all
    @CacheEvict(cacheNames = {"eventList", "eventDetail"}, allEntries = true)
    @Transactional
    public Event create(CreateEventRequest req) {
        Event e = new Event();
        e.setName(req.name());
        e.setVenue(req.venue());
        e.setCity(req.city());
        e.setCategory(StringUtils.hasText(req.category()) ? req.category() : "other");
        e.setDescription(req.description());
        e.setImageUrl(req.imageUrl());
        e.setStartTime(req.startTime());
        e.setPrice(req.price());
        e.setRowsCount(req.rows());
        e.setColsCount(req.cols());
        e.setStatus("ON_SALE");
        eventMapper.insert(e);
        generateSeats(e);
        return e;
    }

    // Generates the full seat grid for an event. Seat prices follow the same
    // front-to-back tiering the UI uses so the map, checkout and tickets agree.
    @Transactional
    public void generateSeats(Event e) {
        int rows = e.getRowsCount();
        int cols = e.getColsCount();
        BigDecimal base = e.getPrice() == null ? BigDecimal.ZERO : e.getPrice();
        for (int r = 1; r <= rows; r++) {
            BigDecimal rowPrice = tierPrice(base, r, rows);
            for (int c = 1; c <= cols; c++) {
                Seat s = new Seat();
                s.setEventId(e.getId());
                s.setRowNo(r);
                s.setColNo(c);
                s.setPrice(rowPrice);
                s.setStatus("AVAILABLE");
                seatMapper.insert(s);
            }
        }
    }

    // Front-of-house rows cost more; the back of the house is cheaper.
    public static BigDecimal tierPrice(BigDecimal base, int row, int rows) {
        double pct = (double) row / Math.max(rows, 1);          // 0..1 front -> back
        double factor = pct <= 0.34 ? 1.50 : pct <= 0.67 ? 1.15 : 0.85;
        return base.multiply(BigDecimal.valueOf(factor)).setScale(2, RoundingMode.HALF_UP);
    }

    // Filtered, sorted, paged catalogue. All filters are optional and additive,
    // so the original `?page&size` contract still behaves exactly as before.
    @Cacheable(cacheNames = "eventList",
            key = "#page + '-' + #size + '-' + (#category?:'') + '-' + (#city?:'') + '-' + (#q?:'') + '-' + (#sort?:'')")
    public PageResult<Event> list(long page, long size, String category, String city, String q, String sort) {
        long p = Math.max(page, 1);
        long s = Math.min(Math.max(size, 1), 60);
        LambdaQueryWrapper<Event> w = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(category) && !"all".equalsIgnoreCase(category)) {
            w.eq(Event::getCategory, category.toLowerCase());
        }
        if (StringUtils.hasText(city) && !"all".equalsIgnoreCase(city)) {
            w.eq(Event::getCity, city);
        }
        if (StringUtils.hasText(q)) {
            String like = q.trim();
            w.and(x -> x.like(Event::getName, like).or().like(Event::getVenue, like).or().like(Event::getCity, like));
        }
        if ("price".equalsIgnoreCase(sort)) {
            w.orderByAsc(Event::getPrice);
        } else if ("price-desc".equalsIgnoreCase(sort)) {
            w.orderByDesc(Event::getPrice);
        } else {
            w.orderByAsc(Event::getStartTime);
        }
        Page<Event> result = eventMapper.selectPage(new Page<>(p, s), w);
        return new PageResult<>(result.getRecords(), result.getTotal(), p, s);
    }

    @Cacheable(cacheNames = "eventDetail", key = "#id")
    public Event get(Long id) {
        Event e = eventMapper.selectById(id);
        if (e == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "Event not found");
        }
        return e;
    }

    public List<SeatView> seatMap(Long eventId) {
        get(eventId);   // 404 if the event doesn't exist
        return seatMapper.selectList(new LambdaQueryWrapper<Seat>()
                        .eq(Seat::getEventId, eventId)
                        .orderByAsc(Seat::getRowNo).orderByAsc(Seat::getColNo))
                .stream()
                .map(s -> new SeatView(s.getId(), s.getRowNo(), s.getColNo(), s.getPrice(), s.getStatus()))
                .toList();
    }

    @Transactional
    public List<SeatView> hold(HoldSeatsRequest req) {
        Event event = get(req.eventId());
        if (!"ON_SALE".equals(event.getStatus())) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "Event is not on sale");
        }
        Set<Long> ids = new HashSet<>(req.seatIds());       // ignore duplicate ids in the request
        for (Long seatId : ids) {
            if (seatMapper.hold(seatId, req.eventId(), req.holdRef()) == 0) {
                // throwing a RuntimeException rolls back every seat taken so far
                throw new BusinessException(ErrorCode.SEAT_UNAVAILABLE);
            }
        }
        return seatMapper.selectBatchIds(ids).stream()
                .map(s -> new SeatView(s.getId(), s.getRowNo(), s.getColNo(), s.getPrice(), s.getStatus()))
                .toList();
    }

    public int release(String holdRef) {
        return seatMapper.release(holdRef);
    }

    @Transactional
    public int confirm(String holdRef, int expected) {
        int n = seatMapper.confirm(holdRef);
        if (n == expected) {
            return n;
        }
        // A retry after a successful confirm finds the seats already SOLD: stay idempotent
        // instead of failing a settlement that has, in fact, already been applied.
        if (n == 0 && seatMapper.countSold(holdRef) == expected) {
            return expected;
        }
        throw new BusinessException(ErrorCode.SEAT_UNAVAILABLE, "Seats could not be confirmed");
    }

}
