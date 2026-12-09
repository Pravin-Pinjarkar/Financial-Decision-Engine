package com.liquidex.service;

import com.liquidex.dto.ForecastDto;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;

@Service
public class ForecastService {

    /**
     * No cashflow forecast inputs or historical cashflow schedules are persisted in MongoDB.
     * Per strict database-only policy, return an empty list rather than fabricating future values.
     */
    public List<ForecastDto> getForecast() {
        return Collections.emptyList();
    }
}
