package com.veloraa.feedback.api;

/** Rollup for the admin feedback view: how many reviews and the average star rating. */
public record FeedbackSummary(long count, double averageRating) {
}
