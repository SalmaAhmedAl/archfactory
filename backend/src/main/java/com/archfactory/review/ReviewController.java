package com.archfactory.review;

import com.archfactory.support.ClasspathText;
import com.archfactory.web.DemoActorResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class ReviewController {

    private final ReviewService reviews;
    private final DemoActorResolver actors;

    public ReviewController(ReviewService reviews, DemoActorResolver actors) {
        this.reviews = reviews;
        this.actors = actors;
    }

    @PostMapping("/api/reviews")
    public ReviewModels.ReviewView create(
            @Valid @RequestBody ReviewModels.CreateReviewRequest request,
            HttpServletRequest http
    ) {
        return reviews.create(request.markdown(), actors.resolve(http));
    }

    @GetMapping("/api/reviews")
    public List<ReviewModels.ReviewView> list() {
        return reviews.list();
    }

    @GetMapping("/api/reviews/{id}")
    public ReviewModels.ReviewView get(@PathVariable UUID id) {
        return reviews.get(id);
    }

    @GetMapping("/api/samples/adr")
    public ReviewModels.SampleAdr sample() {
        return new ReviewModels.SampleAdr(
                "ADR-0001-payment-status-caching.md",
                ClasspathText.read("sample-adrs/ADR-0001-payment-status-caching.md"));
    }
}
