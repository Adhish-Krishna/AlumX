package psgtech.cse.linkedindataextractor.processor.voyager;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import psgtech.cse.linkedindataextractor.processor.model.ExtractedProfile.ExtractedPosition;

/**
 * Extracts normalized top-card, position, education, and PSG CSE metadata from Voyager payloads.
 */
public final class VoyagerExtractor {

    private VoyagerExtractor() {
    }

    public record TopCard(String publicIdentifier, String profileUrn, String fullName, String profilePic) {
    }

    public record EducationEntry(
            String school,
            String degree,
            String fieldOfStudy,
            Integer startYear,
            Integer endYear) {
    }

    public record EducationSummary(String summary, Integer graduationYear, boolean psgCse) {
    }

    public static Map<String, Object> findProfileEntity(Map<String, Object> payload) {
        if (payload == null) {
            return null;
        }
        Map<String, Object> resolved = VoyagerNormalizer.resolve(payload);
        List<Map<String, Object>> candidates = VoyagerNormalizer.entitiesOfType(payload, ".Profile");
        if (!candidates.isEmpty()) {
            return candidates.getFirst();
        }
        Object elements = resolved.get("elements");
        if (elements instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> map) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> cast = (Map<String, Object>) map;
                    return cast;
                }
            }
        }
        return null;
    }

    public static TopCard extractTopCard(Map<String, Object> entity, String fallbackSlug) {
        if (entity == null) {
            return new TopCard(fallbackSlug, null, null, null);
        }
        String first = cleanText(entity.get("firstName"));
        String last = cleanText(entity.get("lastName"));
        String full = joinNonBlank(first, last);
        String slug = cleanText(entity.get("publicIdentifier"));
        String urn = cleanText(entity.get("entityUrn"));
        String pic = sanitizeHttpsUrl(largestImageUrl(entity.get("profilePicture")));
        if (pic == null) {
            pic = sanitizeHttpsUrl(largestImageUrl(entity.get("picture")));
        }
        return new TopCard(slug != null ? slug : fallbackSlug, urn, truncate(full, 255), pic);
    }

    public static TopCard extractTopCardFromProfileView(Map<String, Object> payload, String fallbackSlug) {
        Map<String, Object> root = asMap(payload.get("data"));
        if (root == null) {
            root = payload;
        }
        Map<String, Object> profile = asMap(root.get("profile"));
        if (profile == null) {
            profile = root;
        }
        Map<String, Object> mini = asMap(profile.get("miniProfile"));
        String first = firstNonNull(cleanText(profile.get("firstName")), mini != null ? cleanText(mini.get("firstName")) : null);
        String last = firstNonNull(cleanText(profile.get("lastName")), mini != null ? cleanText(mini.get("lastName")) : null);
        String full = joinNonBlank(first, last);
        String slug = mini != null ? cleanText(mini.get("publicIdentifier")) : null;
        String urn = firstNonNull(cleanText(profile.get("entityUrn")), mini != null ? cleanText(mini.get("entityUrn")) : null);
        Object picNode = mini != null && mini.get("picture") != null ? mini.get("picture") : profile.get("picture");
        String pic = sanitizeHttpsUrl(largestImageUrl(picNode));
        return new TopCard(slug != null ? slug : fallbackSlug, urn, truncate(full, 255), pic);
    }

    public static List<ExtractedPosition> extractDashPositions(
            Map<String, Object> groupsPayload,
            Map<String, Object> positionsPayload) {
        List<Map<String, Object>> rawPositions = elements(positionsPayload);
        List<ExtractedPosition> built = new ArrayList<>();
        Map<String, List<ExtractedPosition>> byCompany = new LinkedHashMap<>();

        for (Map<String, Object> item : rawPositions) {
            String title = truncate(textField(item, "title"), 255);
            String company = truncate(textField(item, "companyName"), 255);
            if (title == null || company == null) {
                continue;
            }
            String logo = sanitizeHttpsUrl(largestImageUrl(item.get("company")));
            Integer endYear = extractDateYear(item, "end");
            boolean isCurrent = endYear == null;
            ExtractedPosition pos = new ExtractedPosition(company, logo, title, isCurrent);
            built.add(pos);

            String key = firstNonNull(cleanText(item.get("companyUrn")), company);
            byCompany.computeIfAbsent(key, ignored -> new ArrayList<>()).add(pos);
        }

        List<Map<String, Object>> groups = elements(groupsPayload);
        if (groups.isEmpty()) {
            return ensureSingleLatest(built);
        }

        List<ExtractedPosition> out = new ArrayList<>();
        java.util.Set<String> claimed = new java.util.HashSet<>();
        for (Map<String, Object> group : groups) {
            String companyUrn = cleanText(group.get("companyUrn"));
            if (companyUrn == null) {
                continue;
            }
            List<ExtractedPosition> roles = byCompany.get(companyUrn);
            if (roles == null || roles.isEmpty()) {
                continue;
            }
            claimed.add(companyUrn);
            String groupCompany = truncate(textField(group, "companyName"), 255);
            for (ExtractedPosition role : roles) {
                out.add(new ExtractedPosition(
                        groupCompany != null ? groupCompany : role.company(),
                        role.logo(),
                        role.title(),
                        role.latest()));
            }
        }
        for (Map.Entry<String, List<ExtractedPosition>> entry : byCompany.entrySet()) {
            if (!claimed.contains(entry.getKey())) {
                out.addAll(entry.getValue());
            }
        }
        return ensureSingleLatest(out);
    }

    public static List<ExtractedPosition> extractProfileViewPositions(Map<String, Object> payload) {
        List<ExtractedPosition> out = new ArrayList<>();
        for (Map<String, Object> item : profileViewSection(payload, "positionView")) {
            String title = truncate(cleanText(item.get("title")), 255);
            String company = truncate(cleanText(item.get("companyName")), 255);
            if (title == null || company == null) {
                continue;
            }
            Map<String, Object> companyMap = asMap(item.get("company"));
            Object logoNode = companyMap != null && companyMap.get("miniCompany") != null
                    ? companyMap.get("miniCompany")
                    : companyMap;
            String logo = sanitizeHttpsUrl(largestImageUrl(logoNode));
            Map<String, Object> period = asMap(item.get("timePeriod"));
            Integer endYear = period != null ? extractYear(period.get("endDate")) : null;
            out.add(new ExtractedPosition(company, logo, title, endYear == null));
        }
        return ensureSingleLatest(out);
    }

    public static List<EducationEntry> extractDashEducations(Map<String, Object> payload) {
        List<EducationEntry> out = new ArrayList<>();
        for (Map<String, Object> item : elements(payload)) {
            String school = textField(item, "schoolName");
            String degree = textField(item, "degreeName");
            String field = textField(item, "fieldOfStudy");
            Integer startYear = extractDateYear(item, "start");
            Integer endYear = extractDateYear(item, "end");
            if (school != null || degree != null || field != null) {
                out.add(new EducationEntry(school, degree, field, startYear, endYear));
            }
        }
        return out;
    }

    public static List<EducationEntry> extractProfileViewEducations(Map<String, Object> payload) {
        List<EducationEntry> out = new ArrayList<>();
        for (Map<String, Object> item : profileViewSection(payload, "educationView")) {
            String school = cleanText(item.get("schoolName"));
            String degree = cleanText(item.get("degreeName"));
            String field = cleanText(item.get("fieldOfStudy"));
            Map<String, Object> period = asMap(item.get("timePeriod"));
            Integer startYear = period != null ? extractYear(period.get("startDate")) : null;
            Integer endYear = period != null ? extractYear(period.get("endDate")) : null;
            if (school != null || degree != null || field != null) {
                out.add(new EducationEntry(school, degree, field, startYear, endYear));
            }
        }
        return out;
    }

    public static EducationSummary summarizeEducation(List<EducationEntry> entries) {
        if (entries == null || entries.isEmpty()) {
            return new EducationSummary(null, null, false);
        }
        boolean psgCse = false;
        Integer psgYear = null;
        Integer fallbackYear = null;
        List<String> formatted = new ArrayList<>();

        for (EducationEntry entry : entries) {
            Integer entryYear = entry.endYear() != null ? entry.endYear() : entry.startYear();
            if (fallbackYear == null && entryYear != null) {
                fallbackYear = entryYear;
            }
            if (isPsgCseEntry(entry)) {
                psgCse = true;
                if (psgYear == null && entryYear != null) {
                    psgYear = entryYear;
                }
            }
            String line = formatEducationEntry(entry);
            if (line != null) {
                formatted.add(line);
            }
        }
        String summary = formatted.isEmpty() ? null : String.join(" | ", formatted);
        return new EducationSummary(summary, psgYear != null ? psgYear : fallbackYear, psgCse);
    }

    static boolean isPsgCseEntry(EducationEntry entry) {
        String school = entry.school() == null ? "" : entry.school().toLowerCase(Locale.ROOT);
        boolean isPsg = school.contains("psg") && (school.contains("tech") || school.contains("college of technology"));
        if (!isPsg) {
            return false;
        }
        String study = ((entry.fieldOfStudy() == null ? "" : entry.fieldOfStudy()) + " "
                + (entry.degree() == null ? "" : entry.degree())).toLowerCase(Locale.ROOT);
        return study.contains("computer science") || study.contains("cse") || study.contains("c.s.e");
    }

    private static String formatEducationEntry(EducationEntry entry) {
        StringBuilder sb = new StringBuilder();
        if (entry.degree() != null) {
            sb.append(entry.degree());
        }
        if (entry.fieldOfStudy() != null) {
            if (!sb.isEmpty()) sb.append(" - ");
            sb.append(entry.fieldOfStudy());
        }
        if (entry.school() != null) {
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(entry.school());
        }
        if (entry.startYear() != null || entry.endYear() != null) {
            sb.append(" (")
              .append(entry.startYear() != null ? entry.startYear() : "?")
              .append("-")
              .append(entry.endYear() != null ? entry.endYear() : "?")
              .append(")");
        }
        return sb.isEmpty() ? null : sb.toString();
    }

    private static List<ExtractedPosition> ensureSingleLatest(List<ExtractedPosition> positions) {
        if (positions.isEmpty()) {
            return positions;
        }
        boolean anyLatest = positions.stream().anyMatch(ExtractedPosition::latest);
        if (anyLatest) {
            return positions;
        }
        List<ExtractedPosition> updated = new ArrayList<>(positions.size());
        ExtractedPosition first = positions.getFirst();
        updated.add(new ExtractedPosition(first.company(), first.logo(), first.title(), true));
        for (int i = 1; i < positions.size(); i++) {
            updated.add(positions.get(i));
        }
        return updated;
    }

    static List<Map<String, Object>> elements(Map<String, Object> payload) {
        if (payload == null) {
            return List.of();
        }
        for (String key : List.of("elements", "*elements")) {
            Object found = payload.get(key);
            if (found instanceof List<?> list) {
                return toMapList(list);
            }
        }
        Map<String, Object> data = asMap(payload.get("data"));
        return data != null ? elements(data) : List.of();
    }

    static List<Map<String, Object>> profileViewSection(Map<String, Object> payload, String key) {
        if (payload == null) {
            return List.of();
        }
        Map<String, Object> data = asMap(payload.get("data"));
        List<Map<String, Object>> containers = data != null ? List.of(data, payload) : List.of(payload);
        for (Map<String, Object> container : containers) {
            Object view = container.get(key);
            if (view instanceof Map<?, ?> viewMap) {
                Object elems = viewMap.get("elements");
                if (elems instanceof List<?> list) {
                    return toMapList(list);
                }
            } else if (view instanceof List<?> list) {
                return toMapList(list);
            }
        }
        return List.of();
    }

    static String largestImageUrl(Object node) {
        Map<String, Object> vector = findVectorImage(node, 0);
        if (vector == null) {
            return null;
        }
        String root = cleanText(vector.get("rootUrl"));
        Object artifactsObj = vector.get("artifacts");
        if (root == null || !(artifactsObj instanceof List<?> artifacts)) {
            return null;
        }
        String bestUrl = null;
        int bestWidth = -1;
        for (Object item : artifacts) {
            Map<String, Object> artifact = asMap(item);
            if (artifact == null) {
                continue;
            }
            String segment = cleanText(artifact.get("fileIdentifyingUrlPathSegment"));
            if (segment == null) {
                continue;
            }
            int width = asInt(artifact.get("width")) != null ? asInt(artifact.get("width")) : 0;
            if (bestUrl == null || width >= bestWidth) {
                bestWidth = width;
                bestUrl = root + segment;
            }
        }
        return bestUrl;
    }

    private static Map<String, Object> findVectorImage(Object node, int depth) {
        if (depth > 8 || node == null) {
            return null;
        }
        if (node instanceof Map<?, ?> raw) {
            @SuppressWarnings("unchecked")
            Map<String, Object> map = (Map<String, Object>) raw;
            if (map.containsKey("rootUrl") && map.containsKey("artifacts")) {
                return map;
            }
            Object vector = map.get("vectorImage");
            if (vector instanceof Map<?, ?>) {
                Map<String, Object> found = findVectorImage(vector, depth + 1);
                if (found != null) return found;
            }
            for (Object value : map.values()) {
                Map<String, Object> found = findVectorImage(value, depth + 1);
                if (found != null) return found;
            }
        } else if (node instanceof List<?> list) {
            for (Object item : list) {
                Map<String, Object> found = findVectorImage(item, depth + 1);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static Integer extractDateYear(Map<String, Object> item, String edge) {
        Map<String, Object> span = asMap(item.get("dateRange"));
        if (span == null) {
            span = asMap(item.get("timePeriod"));
        }
        if (span == null) {
            return null;
        }
        return extractYear(span.get(edge));
    }

    private static Integer extractYear(Object dateObj) {
        Map<String, Object> map = asMap(dateObj);
        return map != null ? asInt(map.get("year")) : null;
    }

    private static String textField(Map<String, Object> item, String key) {
        String direct = cleanText(item.get(key));
        if (direct != null) {
            return direct;
        }
        String multiKey = "multiLocale" + Character.toUpperCase(key.charAt(0)) + key.substring(1);
        Map<String, Object> localized = asMap(item.get(multiKey));
        if (localized != null) {
            for (Object value : localized.values()) {
                String found = cleanText(value);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static List<Map<String, Object>> toMapList(List<?> list) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Object item : list) {
            Map<String, Object> map = asMap(item);
            if (map != null) {
                out.add(map);
            }
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object obj) {
        return obj instanceof Map<?, ?> map ? (Map<String, Object>) map : null;
    }

    private static Integer asInt(Object obj) {
        if (obj instanceof Number n) return n.intValue();
        if (obj instanceof String s) {
            try { return Integer.parseInt(s.trim()); } catch (NumberFormatException ignored) { return null; }
        }
        return null;
    }

    private static String cleanText(Object obj) {
        if (!(obj instanceof String s)) return null;
        String trimmed = s.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String joinNonBlank(String a, String b) {
        if (a != null && b != null) return a + " " + b;
        return a != null ? a : b;
    }

    private static String firstNonNull(String a, String b) {
        return a != null ? a : b;
    }

    private static String sanitizeHttpsUrl(String url) {
        if (url == null || !url.startsWith("https://") || url.length() > 2048) {
            return null;
        }
        return url;
    }

    private static String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }
}
