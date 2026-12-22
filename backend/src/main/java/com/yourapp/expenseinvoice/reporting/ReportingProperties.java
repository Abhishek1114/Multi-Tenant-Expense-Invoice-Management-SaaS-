package com.yourapp.expenseinvoice.reporting;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.ZoneId;

/** app.reporting.zone decides what "today" is and where a day starts and ends in reports. */
@ConfigurationProperties(prefix = "app.reporting")
public record ReportingProperties(@DefaultValue("Asia/Kolkata") ZoneId zone) {
}
