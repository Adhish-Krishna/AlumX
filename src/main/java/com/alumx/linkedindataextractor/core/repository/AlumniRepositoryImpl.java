package com.alumx.linkedindataextractor.core.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import com.alumx.linkedindataextractor.core.domain.Alumni;

public class AlumniRepositoryImpl implements AlumniRepositoryCustom {

    private static final int MAX_QUERY_TOKENS = 5;
    private static final Pattern FOUR_DIGIT_YEAR = Pattern.compile("^\\d{4}$");
    private static final int MIN_YEAR = 1900;
    private static final int MAX_YEAR = 2100;

    private final EntityManager entityManager;

    public AlumniRepositoryImpl(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    @SuppressWarnings("unchecked")
    public Page<Alumni> searchAlumni(AlumniSearchCriteria criteria, Pageable pageable) {
        List<String> predicates = new ArrayList<>();
        Map<String, Object> params = new LinkedHashMap<>();

        if (criteria.status() != null) {
            predicates.add("a.status = :status");
            params.put("status", criteria.status().name());
        }
        if (criteria.filterMatched() != null) {
            predicates.add("a.filter_matched = :filterMatched");
            params.put("filterMatched", criteria.filterMatched());
        }
        if (criteria.year() != null) {
            predicates.add("a.year = :year");
            params.put("year", criteria.year());
        }
        if (hasText(criteria.name())) {
            predicates.add("a.name ILIKE :name ESCAPE '\\'");
            params.put("name", containsPattern(criteria.name()));
        }
        if (hasText(criteria.education())) {
            predicates.add("a.education ILIKE :education ESCAPE '\\'");
            params.put("education", containsPattern(criteria.education()));
        }
        if (hasText(criteria.company())) {
            predicates.add(
                    "EXISTS (SELECT 1 FROM position p JOIN company c ON c.id = p.company_id "
                            + "WHERE p.url = a.url AND c.name ILIKE :company ESCAPE '\\')");
            params.put("company", containsPattern(criteria.company()));
        }
        if (hasText(criteria.position())) {
            predicates.add(
                    "EXISTS (SELECT 1 FROM position p "
                            + "WHERE p.url = a.url AND p.position ILIKE :position ESCAPE '\\')");
            params.put("position", containsPattern(criteria.position()));
        }

        if (hasText(criteria.query())) {
            List<String> tokens = tokenizeQuery(criteria.query());
            for (int i = 0; i < tokens.size(); i++) {
                String token = tokens.get(i);
                String patternParam = "qt" + i;
                params.put(patternParam, containsPattern(token));

                StringBuilder orClause = new StringBuilder("(");
                orClause.append("a.name ILIKE :").append(patternParam).append(" ESCAPE '\\'");
                orClause.append(" OR a.education ILIKE :").append(patternParam).append(" ESCAPE '\\'");
                if (criteria.includeSlugInQuery()) {
                    orClause.append(" OR a.url ILIKE :").append(patternParam).append(" ESCAPE '\\'");
                }
                orClause.append(" OR EXISTS (SELECT 1 FROM position p JOIN company c ON c.id = p.company_id ")
                        .append("WHERE p.url = a.url AND (c.name ILIKE :").append(patternParam)
                        .append(" ESCAPE '\\' OR p.position ILIKE :").append(patternParam)
                        .append(" ESCAPE '\\'))");

                Integer parsedYear = parseYearToken(token);
                if (parsedYear != null) {
                    String yearParam = "qy" + i;
                    params.put(yearParam, parsedYear);
                    orClause.append(" OR a.year = :").append(yearParam);
                }
                orClause.append(')');
                predicates.add(orClause.toString());
            }
        }

        String whereClause = predicates.isEmpty() ? "" : " WHERE " + String.join(" AND ", predicates);
        String orderBy = criteria.orderByYearDesc()
                ? " ORDER BY a.year DESC NULLS LAST, a.created_at DESC, a.url ASC"
                : " ORDER BY a.created_at DESC, a.url ASC";

        String selectSql = "SELECT a.* FROM alumni a" + whereClause + orderBy;
        Query selectQuery = entityManager.createNativeQuery(selectSql, Alumni.class);
        bindParams(selectQuery, params);
        selectQuery.setFirstResult((int) pageable.getOffset());
        selectQuery.setMaxResults(pageable.getPageSize());

        List<Alumni> content = selectQuery.getResultList();

        long total;
        if (pageable.getOffset() == 0 && content.size() < pageable.getPageSize()) {
            total = content.size();
        } else {
            String countSql = "SELECT COUNT(*) FROM alumni a" + whereClause;
            Query countQuery = entityManager.createNativeQuery(countSql);
            bindParams(countQuery, params);
            total = ((Number) countQuery.getSingleResult()).longValue();
        }

        return new PageImpl<>(content, pageable, total);
    }

    @Override
    public AdminStatusCountsProjection countAdminStatuses() {
        String sql = "SELECT "
                + "COUNT(*), "
                + "COUNT(*) FILTER (WHERE status = 'SCHEDULED'), "
                + "COUNT(*) FILTER (WHERE status = 'PENDING'), "
                + "COUNT(*) FILTER (WHERE status = 'PROCESSING'), "
                + "COUNT(*) FILTER (WHERE status = 'FINISHED'), "
                + "COUNT(*) FILTER (WHERE status = 'FAILED'), "
                + "COUNT(*) FILTER (WHERE filter_matched = FALSE) "
                + "FROM alumni";
        Object[] row = (Object[]) entityManager.createNativeQuery(sql).getSingleResult();
        return new AdminStatusCountsProjection(
                toLong(row[0]),
                toLong(row[1]),
                toLong(row[2]),
                toLong(row[3]),
                toLong(row[4]),
                toLong(row[5]),
                toLong(row[6]));
    }

    static String escapeLike(String raw) {
        return raw.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    static String containsPattern(String raw) {
        return "%" + escapeLike(raw.trim()) + "%";
    }

    static List<String> tokenizeQuery(String query) {
        Set<String> tokens = new LinkedHashSet<>();
        for (String part : query.trim().split("\\s+")) {
            if (!part.isEmpty()) {
                tokens.add(part);
                if (tokens.size() >= MAX_QUERY_TOKENS) {
                    break;
                }
            }
        }
        return new ArrayList<>(tokens);
    }

    static Integer parseYearToken(String token) {
        if (!FOUR_DIGIT_YEAR.matcher(token).matches()) {
            return null;
        }
        int parsed = Integer.parseInt(token);
        return (parsed >= MIN_YEAR && parsed <= MAX_YEAR) ? parsed : null;
    }

    private static boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private static void bindParams(Query query, Map<String, Object> params) {
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            query.setParameter(entry.getKey(), entry.getValue());
        }
    }

    private static long toLong(Object value) {
        return value == null ? 0L : ((Number) value).longValue();
    }
}
