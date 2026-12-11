package com.jia.academy.content.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.net.URI;
import java.net.URISyntaxException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class LessonContentValidator {
    static final int SUPPORTED_SCHEMA_VERSION = 1;
    static final int EDITORIAL_SCHEMA_VERSION = 2;
    static final int MAX_BLOCKS = 250;
    static final int MAX_CONTENT_BYTES = 1_048_576;
    static final int MAX_TEXT_FIELD_CHARS = 200_000;
    static final int MAX_INTERVIEW_ANSWER_POINTS = 20;
    static final int MAX_INTERVIEW_ANSWER_POINT_CHARS = 10_000;
    private final ObjectMapper mapper;

    public LessonContentValidator(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public void validate(String contentJson) {
        if (contentJson == null || contentJson.getBytes(StandardCharsets.UTF_8).length > MAX_CONTENT_BYTES) {
            badRequest("Lesson content must not exceed 1 MiB");
        }
        try {
            JsonNode root = mapper.readTree(contentJson);
            if (root == null || !root.isObject()) {
                badRequest("Content must be a JSON object");
            }
            JsonNode schemaVersion = root.path("schemaVersion");
            int version = schemaVersion.isIntegralNumber() ? schemaVersion.asInt(-1) : -1;
            if (version != SUPPORTED_SCHEMA_VERSION && version != EDITORIAL_SCHEMA_VERSION) {
                badRequest("Unsupported lesson content schema version");
            }
            if (version == EDITORIAL_SCHEMA_VERSION) {
                validateEditorialChecklist(root);
            }
            JsonNode blocks = root.path("blocks");
            if (!blocks.isArray()) {
                badRequest("Content must include a blocks array");
            }
            if (blocks.size() > MAX_BLOCKS) {
                badRequest("Lesson content cannot contain more than " + MAX_BLOCKS + " blocks");
            }
            for (int i = 0; i < blocks.size(); i++) {
                JsonNode block = blocks.get(i);
                if (!block.isObject()) {
                    badRequest("Content block " + i + " must be an object");
                }
                validateBlock(block, i);
            }
        } catch (ResponseStatusException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Content JSON is invalid");
        }
    }

    private void validateEditorialChecklist(JsonNode root) {
        JsonNode checklist = root.path("editorialChecklist");
        if (!checklist.isObject()) {
            badRequest("editorialChecklist must be an object for schemaVersion 2");
        }
        JsonNode checklistVersion = checklist.path("version");
        if (!checklistVersion.isIntegralNumber() || checklistVersion.asInt(-1) != 1) {
            badRequest("editorialChecklist.version must be 1");
        }
        JsonNode checks = checklist.path("checks");
        if (!checks.isObject()) {
            badRequest("editorialChecklist.checks must be an object");
        }
        String[] requiredChecks = {
                "learningObjectives",
                "speakableAnswer",
                "deepExplanation",
                "codeVersionVerified",
                "tradeoffs",
                "pitfalls",
                "practice",
                "referencesReviewed"
        };
        for (String check : requiredChecks) {
            JsonNode value = checks.path(check);
            if (!value.isBoolean() || !value.asBoolean()) {
                badRequest("editorialChecklist.checks." + check
                        + " must be true before this lesson can be saved");
            }
        }
    }

    private void validateBlock(JsonNode block, int index) {
        String type = block.path("type").asText("");
        if (type.isBlank()) {
            badRequest("Content block " + index + " requires a non-empty type");
        }
        switch (type) {
            case "markdown", "callout" -> requireText(block, "body", index);
            case "code" -> {
                requireText(block, "source", index);
                requireText(block, "language", index);
            }
            case "resourceLink" -> validateResourceLink(block, index);
            case "interviewAnswer" -> {
                JsonNode body = block.path("body");
                if (!body.isArray() || body.isEmpty() || body.size() > MAX_INTERVIEW_ANSWER_POINTS) {
                    badRequest("Interview answer block " + index + " must contain between 1 and " + MAX_INTERVIEW_ANSWER_POINTS + " points");
                }
                for (JsonNode point : body) {
                    if (!point.isTextual() || point.asText().isBlank()) {
                        badRequest("Interview answer block " + index + " contains an empty point");
                    }
                    if (point.asText().length() > MAX_INTERVIEW_ANSWER_POINT_CHARS) {
                        badRequest("Interview answer block " + index + " contains a point exceeding the maximum length");
                    }
                }
            }
            default -> {
                // Forward-compatible: clients safely skip unknown block types.
            }
        }
    }

    private void validateResourceLink(JsonNode block, int index) {
        requireText(block, "url", index);
        requireText(block, "label", index);
        requireText(block, "sourceTitle", index);
        requireText(block, "accessedAt", index);
        requireText(block, "licenseNotes", index);
        if (block.path("url").asText().length() > 2048
                || block.path("label").asText().length() > 200
                || block.path("sourceTitle").asText().length() > 300
                || block.path("licenseNotes").asText().length() > 1000) {
            badRequest("Resource link block " + index + " exceeds a provenance field length limit");
        }
        if (block.has("authorPublisher")
                && (!block.path("authorPublisher").isTextual()
                    || block.path("authorPublisher").asText().isBlank()
                    || block.path("authorPublisher").asText().length() > 200)) {
            badRequest("Resource link block " + index + " authorPublisher must be non-empty and at most 200 characters when supplied");
        }
        try {
            java.time.LocalDate.parse(block.path("accessedAt").asText());
        } catch (java.time.DateTimeException ex) {
            badRequest("Resource link block " + index + " accessedAt must be a valid ISO date");
        }
        try {
            URI uri = new URI(block.path("url").asText());
            if (!isSafePublicHttpsSource(uri)) {
                badRequest("Resource link block " + index + " must use an absolute public HTTPS URL without embedded credentials");
            }
        } catch (URISyntaxException ex) {
            badRequest("Resource link block " + index + " must contain a valid HTTPS URL");
        }
        if (block.has("title") && (!block.path("title").isTextual() || block.path("title").asText().isBlank())) {
            badRequest("Resource link block " + index + " title must be non-empty when supplied");
        }
    }

    private static boolean isSafePublicHttpsSource(URI uri) {
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null) {
            return false;
        }
        String host = uri.getHost().toLowerCase(java.util.Locale.ROOT);
        if (host.equals("localhost") || host.endsWith(".localhost") || host.endsWith(".local")) return false;
        if (host.contains(":") || host.matches("\\d{1,3}(\\.\\d{1,3}){3}")) {
            try {
                java.net.InetAddress address = java.net.InetAddress.getByName(host);
                return !address.isAnyLocalAddress() && !address.isLoopbackAddress()
                        && !address.isLinkLocalAddress() && !address.isSiteLocalAddress()
                        && !address.isMulticastAddress();
            } catch (java.net.UnknownHostException invalidAddress) {
                return false;
            }
        }
        return true;
    }

    private void requireText(JsonNode block, String field, int index) {
        if (!block.path(field).isTextual() || block.path(field).asText().isBlank()) {
            badRequest("Content block " + index + " requires a non-empty " + field);
        }
        if (block.path(field).asText().length() > MAX_TEXT_FIELD_CHARS) {
            badRequest("Content block " + index + " field " + field + " exceeds the maximum length");
        }
    }

    private void badRequest(String message) {
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
