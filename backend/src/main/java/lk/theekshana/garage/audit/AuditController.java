package lk.theekshana.garage.audit;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import lk.theekshana.garage.common.ApiResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/audit-logs")
@Validated
public class AuditController {
    private static final List<String> SORT_FIELDS = List.of(
            "timestamp", "action", "actorId", "actorRole", "targetCollection", "targetId");

    private final MongoTemplate mongoTemplate;

    public AuditController(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Page<AuditLog>> list(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(5000) int size,
            @RequestParam(defaultValue = "createdAt,desc") String sort,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String actorId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        if (from != null && to != null && to.isBefore(from)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "'to' date must be on or after 'from'");
        }

        Pageable pageable = PageRequest.of(page, size, parseSort(sort));
        List<Criteria> filters = new ArrayList<>();
        if (action != null && !action.isBlank()) filters.add(Criteria.where("action").is(action));
        if (actorId != null && !actorId.isBlank()) filters.add(Criteria.where("actorId").is(actorId));
        if (from != null) {
            filters.add(Criteria.where("timestamp").gte(from.atStartOfDay(ZoneOffset.UTC).toInstant()));
        }
        if (to != null) {
            filters.add(Criteria.where("timestamp").lt(to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant()));
        }
        Criteria criteria = filters.isEmpty() ? new Criteria()
                : new Criteria().andOperator(filters.toArray(Criteria[]::new));
        Query pageQuery = Query.query(criteria).with(pageable);
        List<AuditLog> rows = mongoTemplate.find(pageQuery, AuditLog.class);
        long total = mongoTemplate.count(Query.query(criteria), AuditLog.class);
        return ApiResponse.ok(new PageImpl<>(rows, pageable, total));
    }

    private Sort parseSort(String sort) {
        String[] parts = sort.split(",", -1);
        if (parts.length != 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Sort must use field,direction format");
        }
        String property = "createdAt".equals(parts[0]) ? "timestamp" : parts[0];
        if (!SORT_FIELDS.contains(property)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported audit log sort field");
        }
        try {
            return Sort.by(Sort.Direction.fromString(parts[1]), property);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Sort direction must be asc or desc");
        }
    }
}
