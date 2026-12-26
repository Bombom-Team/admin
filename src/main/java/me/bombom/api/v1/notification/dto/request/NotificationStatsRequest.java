package me.bombom.api.v1.notification.dto.request;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import me.bombom.api.v1.common.exception.CIllegalArgumentException;
import me.bombom.api.v1.common.exception.ErrorDetail;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.format.annotation.DateTimeFormat.ISO;

/**
 * 조회 기간. Asia/Seoul 날짜 기준이며 from, to를 모두 포함한다.
 */
public record NotificationStatsRequest(
        @DateTimeFormat(iso = ISO.DATE)
        LocalDate from,

        @DateTimeFormat(iso = ISO.DATE)
        LocalDate to
) {

    public static final long MAX_PERIOD_DAYS = 90;

    public void validatePeriod() {
        if (isPeriodInvalid()) {
            throw new CIllegalArgumentException(ErrorDetail.INVALID_REQUEST_PARAMETER_VALIDATION)
                    .addContext("from", from)
                    .addContext("to", to);
        }
    }

    private boolean isPeriodInvalid() {
        if (from == null || to == null || to.isBefore(from)) {
            return true;
        }
        return ChronoUnit.DAYS.between(from, to) + 1 > MAX_PERIOD_DAYS;
    }
}
