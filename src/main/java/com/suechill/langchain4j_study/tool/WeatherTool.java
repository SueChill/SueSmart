package com.suechill.langchain4j_study.tool;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.StringJoiner;
import java.util.zip.GZIPInputStream;

/**
 * 天气工具。
 */
@Component
public class WeatherTool {

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${weather.qweather.api-key:}")
    private String apiKey;

    @Value("${weather.qweather.api-base-url:}")
    private String apiBaseUrl;

    @Value("${weather.qweather.key-id:}")
    private String keyId;

    @Value("${weather.qweather.project-id:}")
    private String projectId;

    @Value("${weather.qweather.private-key:}")
    private String privateKey;

    @Value("${weather.qweather.jwt-expire-seconds:900}")
    private long jwtExpireSeconds;

    @Value("${weather.qweather.weather-base-url:https://devapi.qweather.com}")
    private String weatherBaseUrl;

    @Value("${weather.qweather.geo-base-url:https://geoapi.qweather.com}")
    private String geoBaseUrl;

    @Value("${weather.qweather.lang:zh}")
    private String lang;

    @Value("${weather.qweather.unit:m}")
    private String unit;

    @Tool("查询指定城市的实时天气。参数支持城市名称、LocationID 或经纬度")
    public String weather(@P("城市名称、LocationID 或经纬度，例如：杭州、北京、101210101、116.41,39.92") String city) {
        if (city == null || city.isBlank()) {
            return "缺少城市名称，无法查询天气。";
        }
        if (!hasJwtConfig() && (apiKey == null || apiKey.isBlank())) {
            return "未配置和风天气认证信息，无法调用。";
        }

        try {
            // 城市名不能直接查天气，先通过 GeoAPI 换成和风 LocationID。
            Location location = resolveLocation(city.trim());
            Map<String, Object> weather = getJson(
                    apiBaseUrlOr(weatherBaseUrl),
                    "/v7/weather/now",
                    Map.of(
                            "location", location.id(),
                            "lang", lang,
                            "unit", unit
                    )
            );

            String code = text(weather.get("code"));
            if (!"200".equals(code)) {
                return "查询天气失败，code=" + code + "。";
            }

            Object nowObject = weather.get("now");
            if (!(nowObject instanceof Map<?, ?> now)) {
                return "查询天气失败";
            }

            return formatWeather(location, now);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "查询天气被中断。";
        } catch (RuntimeException | IOException e) {
            return "查询天气失败：" + e.getMessage();
        }
    }

    private Location resolveLocation(String city) throws IOException, InterruptedException {
        if (isLocationIdOrCoordinate(city)) {
            return new Location(city, city, "", "");
        }

        Map<String, Object> response = getJson(
                apiBaseUrlOr(geoBaseUrl),
                "/geo/v2/city/lookup",
                Map.of(
                        "location", city,
                        "number", "1",
                        "lang", lang
                )
        );

        String code = text(response.get("code"));
        if (!"200".equals(code)) {
            throw new IllegalStateException("城市搜索失败，和风天气返回 code=" + code);
        }

        Object locationsObject = response.get("location");
        if (!(locationsObject instanceof List<?> locations) || locations.isEmpty()) {
            throw new IllegalStateException("没有找到城市：" + city);
        }

        Object first = locations.getFirst();
        if (!(first instanceof Map<?, ?> location)) {
            throw new IllegalStateException("城市搜索结果格式异常。");
        }

        return new Location(
                text(location.get("id")),
                text(location.get("name")),
                text(location.get("adm1")),
                text(location.get("adm2"))
        );
    }

    private Map<String, Object> getJson(String baseUrl, String path, Map<String, String> params)
            throws IOException, InterruptedException {
        URI uri = URI.create(normalizeBaseUrl(baseUrl) + path + "?" + query(params));
        HttpRequest.Builder requestBuilder = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(10))
                .header("Accept", "application/json")
                .header("Accept-Encoding", "gzip")
                .GET();

        addAuthHeader(requestBuilder);
        HttpRequest request = requestBuilder.build();

        HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("HTTP " + response.statusCode() + "，响应：" + decodeBody(response));
        }

        String body = decodeBody(response);
        return objectMapper.readValue(body, new TypeReference<>() {
        });
    }

    private void addAuthHeader(HttpRequest.Builder requestBuilder) {
        // 优先使用本地私钥动态签发 JWT；没有 JWT 配置时才退回 API KEY。
        if (hasJwtConfig()) {
            requestBuilder.header("Authorization", "Bearer " + createJwtToken());
            return;
        }

        String credential = apiKey.trim();
        if (credential.split("\\.").length == 3) {
            requestBuilder.header("Authorization", "Bearer " + credential);
            return;
        }

        requestBuilder.header("X-QW-Api-Key", credential);
    }

    private String createJwtToken() {
        try {
            // 和风 JWT 使用 Ed25519 签名，kid 是凭据 ID，sub 是项目 ID。
            long issuedAt = Instant.now().getEpochSecond() - 30;
            long expiresAt = issuedAt + jwtExpireSeconds;

            Map<String, Object> header = new LinkedHashMap<>();
            header.put("alg", "EdDSA");
            header.put("kid", keyId.trim());

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("sub", projectId.trim());
            payload.put("iat", issuedAt);
            payload.put("exp", expiresAt);

            String headerPart = base64Url(objectMapper.writeValueAsBytes(header));
            String payloadPart = base64Url(objectMapper.writeValueAsBytes(payload));
            String signingInput = headerPart + "." + payloadPart;

            Signature signature = Signature.getInstance("Ed25519");
            signature.initSign(parsePrivateKey(privateKey));
            signature.update(signingInput.getBytes(StandardCharsets.UTF_8));

            return signingInput + "." + base64Url(signature.sign());
        } catch (Exception e) {
            throw new IllegalStateException("生成和风天气 JWT 失败：" + e.getMessage(), e);
        }
    }

    private PrivateKey parsePrivateKey(String privateKeyText) throws Exception {
        // 还原成标准 PKCS8 私钥。
        String normalized = privateKeyText.trim().replace("\\n", "\n");
        String base64 = normalized
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s", "");
        byte[] keyBytes = Base64.getDecoder().decode(base64);
        return KeyFactory.getInstance("Ed25519").generatePrivate(new PKCS8EncodedKeySpec(keyBytes));
    }

    private String base64Url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private boolean hasJwtConfig() {
        return keyId != null && !keyId.isBlank()
                && projectId != null && !projectId.isBlank()
                && privateKey != null && !privateKey.isBlank();
    }

    private String formatWeather(Location location, Map<?, ?> now) {
        StringJoiner joiner = new StringJoiner("，");
        joiner.add(location.displayName() + "当前天气：" + text(now.get("text")));
        joiner.add("温度 " + text(now.get("temp")) + "℃");
        joiner.add("体感 " + text(now.get("feelsLike")) + "℃");
        joiner.add(text(now.get("windDir")) + text(now.get("windScale")) + "级");
        joiner.add("湿度 " + text(now.get("humidity")) + "%");
        joiner.add("观测时间 " + text(now.get("obsTime")));
        return joiner.toString() + "。";
    }

    private String decodeBody(HttpResponse<byte[]> response) throws IOException {
        String encoding = response.headers()
                .firstValue("Content-Encoding")
                .orElse("");
        if (encoding.toLowerCase().contains("gzip")) {
            try (GZIPInputStream gzipInputStream = new GZIPInputStream(new ByteArrayInputStream(response.body()))) {
                return new String(gzipInputStream.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
        return new String(response.body(), StandardCharsets.UTF_8);
    }

    private String apiBaseUrlOr(String fallback) {
        if (apiBaseUrl != null && !apiBaseUrl.isBlank()) {
            return apiBaseUrl;
        }
        return fallback;
    }

    private String normalizeBaseUrl(String baseUrl) {
        String normalized = Objects.requireNonNullElse(baseUrl, "").trim();
        if (normalized.endsWith("/")) {
            return normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }

    private String query(Map<String, String> params) {
        StringJoiner query = new StringJoiner("&");
        params.forEach((key, value) -> query.add(encode(key) + "=" + encode(value)));
        return query.toString();
    }

    private String encode(String value) {
        return URLEncoder.encode(Objects.requireNonNullElse(value, ""), StandardCharsets.UTF_8);
    }

    private boolean isLocationIdOrCoordinate(String value) {
        return value.matches("\\d{9}") || value.matches("-?\\d+(\\.\\d+)?,-?\\d+(\\.\\d+)?");
    }

    private String text(Object value) {
        return Objects.toString(value, "");
    }

    private record Location(String id, String name, String adm1, String adm2) {

        private String displayName() {
            if (adm1 == null || adm1.isBlank()) {
                return name;
            }
            if (adm2 == null || adm2.isBlank() || adm2.equals(name)) {
                return adm1 + name;
            }
            return adm1 + adm2 + name;
        }
    }
}
