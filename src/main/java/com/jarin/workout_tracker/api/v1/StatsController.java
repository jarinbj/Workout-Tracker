package com.jarin.workout_tracker.api.v1;

import com.jarin.workout_tracker.api.v1.dto.WeeklyVolumeResponse;
import com.jarin.workout_tracker.config.UserContextInterceptor;
import com.jarin.workout_tracker.service.StatsService;
import jakarta.validation.constraints.Min;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/stats")
public class StatsController {

    private final StatsService statsService;

    public StatsController(StatsService statsService) {
        this.statsService = statsService;
    }

    @GetMapping("/weekly-volume")
    public WeeklyVolumeResponse getWeeklyVolume(
            @RequestAttribute(UserContextInterceptor.USER_ID_ATTRIBUTE) Long userId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekStart,
            @RequestParam(defaultValue = "0") @Min(value = 0, message = "minSets must be greater than or equal to 0") Integer minSets,
            @RequestParam(required = false) String timeZone
    ) {
        return WeeklyVolumeResponse.from(statsService.getWeeklyVolume(userId, weekStart, minSets, timeZone));
    }
}
