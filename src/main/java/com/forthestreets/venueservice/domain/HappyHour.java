package com.forthestreets.venueservice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;

import java.time.Instant;

@Entity
@DiscriminatorValue(HappyHour.TYPE)
public class HappyHour extends Event {

    public static final String TYPE = "HAPPY_HOUR";

    @Column(name = "drink_specials_detail")
    private String drinkSpecialsDetail;

    @Column(name = "food_specials_detail")
    private String foodSpecialsDetail;

    public HappyHour() { super(); }

    public HappyHour(String title, String description, Instant startTime, Instant endTime,
                     Venue venue, String drinkSpecialsDetail, String foodSpecialsDetail) {
        super(title, description, startTime, endTime, venue);
        this.drinkSpecialsDetail = drinkSpecialsDetail;
        this.foodSpecialsDetail = foodSpecialsDetail;
    }

    @Override
    public String getEventType() { return TYPE; }

    public String getDrinkSpecialsDetail() { return drinkSpecialsDetail; }
    public void setDrinkSpecialsDetail(String detail) { this.drinkSpecialsDetail = detail; }

    public String getFoodSpecialsDetail() { return foodSpecialsDetail; }
    public void setFoodSpecialsDetail(String detail) { this.foodSpecialsDetail = detail; }
}
