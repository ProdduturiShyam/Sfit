package com.sfit.service;

import com.sfit.garment.GarmentExtractor;
import com.sfit.garment.SafeHttpFetcher;
import com.sfit.garment.UrlSafety;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class GarmentExtractService {

    private static final List<String> NON_FASHION_KEYWORDS = Arrays.asList(
            "iphone", "android", "smartphone", "laptop", "macbook", "computer",
            "monitor", "television", "camera", "headphone", "earphone", "earbuds",
            "speaker", "refrigerator", "fridge", "washing machine", "microwave",
            "furniture", "sofa", "mattress", "stationery", "automobile",
            "shampoo", "toothpaste", "supplement"
    );

    private static final List<String> FASHION_KEYWORDS = Arrays.asList(
            "shirt", "t-shirt", "tshirt", "top", "dress", "saree", "sari", "kurta", "kurti",
            "jacket", "coat", "blazer", "sweater", "hoodie", "cardigan", "pant", "pants",
            "jeans", "trouser", "trousers", "skirt", "short", "shorts", "legging", "leggings",
            "jogger", "joggers", "cargo", "lehenga", "gown", "anarkali", "jumpsuit", "suit",
            "blouse", "vest", "chinos", "tunic", "apparel", "clothing", "garment", "outfit",
            "topwear", "bottomwear", "tee"
    );

    private final SafeHttpFetcher httpFetcher;

    public GarmentExtractService(SafeHttpFetcher httpFetcher) {
        this.httpFetcher = httpFetcher;
    }

    public ExtractionOutcome extractFromUrl(String rawUrl) {
        SafeHttpFetcher.FetchResult fetched;
        try {
            fetched = httpFetcher.fetch(rawUrl, new UrlSafety.Policy());
        } catch (IllegalArgumentException e) {
            return ExtractionOutcome.badRequest(e.getMessage());
        } catch (Exception e) {
            return ExtractionOutcome.badRequest("Unable to fetch product URL: " + e.getMessage());
        }

        GarmentExtractor.Extraction extracted = GarmentExtractor.extract(fetched.finalUrl(), fetched.html());
        String displayName = extracted.displayName();
        if (!isFashionApparel(displayName, fetched.html(), fetched.finalUrl().toString())) {
            return ExtractionOutcome.nonFashion(
                    "Not a fashion product. This link doesn't appear to contain clothing or apparel. Please paste a clothing product link.");
        }

        if (!extracted.hasImage()) {
            return ExtractionOutcome.unprocessable(
                    "Unable to extract garment image from " + extracted.platformLabel() + ". Please use manual upload fallback.");
        }

        Map<String, Object> productMap = new LinkedHashMap<>();
        productMap.put("name", displayName);
        productMap.put("brand", extracted.brand() != null ? extracted.brand() : extracted.platformLabel());
        productMap.put("color", extracted.color() != null ? extracted.color() : "Default");
        productMap.put("price", extracted.price() > 0 ? "₹" + Math.round(extracted.price()) : "Price on Store");
        productMap.put("imageUrl", extracted.primaryImageUrl());
        productMap.put("category", extracted.category());
        productMap.put("garmentType", extracted.categoryLabel());
        productMap.put("platform", extracted.platformLabel());
        productMap.put("sourceUrl", extracted.sourceUrl());

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("success", true);
        payload.put("isFashion", true);
        payload.put("productName", displayName);
        payload.put("garmentImage", extracted.primaryImageUrl());
        payload.put("category", extracted.category());
        payload.put("variant", extracted.color() != null ? extracted.color() : "Default");
        payload.put("product", productMap);

        return ExtractionOutcome.ok(payload);
    }

    static boolean isFashionApparel(String title, String html, String pageUrl) {
        String combined = ((title != null ? title : "") + " " + (pageUrl != null ? pageUrl : "")).toLowerCase(Locale.ROOT);
        for (String kw : FASHION_KEYWORDS) {
            if (combined.contains(kw)) {
                return true;
            }
        }
        for (String kw : NON_FASHION_KEYWORDS) {
            if (combined.contains(kw)) {
                return false;
            }
        }
        String lowerHtml = html != null ? html.toLowerCase(Locale.ROOT) : "";
        return lowerHtml.contains("clothing") || lowerHtml.contains("apparel")
                || lowerHtml.contains("fashion") || lowerHtml.contains("topwear")
                || lowerHtml.contains("bottomwear");
    }

    public record ExtractionOutcome(int statusCode, Map<String, Object> body) {
        static ExtractionOutcome ok(Map<String, Object> body) {
            return new ExtractionOutcome(200, body);
        }
        static ExtractionOutcome badRequest(String error) {
            return new ExtractionOutcome(400, Map.of("success", false, "error", error));
        }
        static ExtractionOutcome nonFashion(String error) {
            return new ExtractionOutcome(422, Map.of("success", false, "isFashion", false, "error", error));
        }
        static ExtractionOutcome unprocessable(String error) {
            return new ExtractionOutcome(422, Map.of("success", false, "error", error));
        }
    }
}
