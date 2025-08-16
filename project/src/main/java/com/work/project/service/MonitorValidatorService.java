package com.work.project.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class MonitorValidatorService {
    private final Logger logger = LoggerFactory.getLogger(MonitorValidatorService.class);

    private static final String REGEX = "^[a-zA-Z0-9-]+\\.[a-zA-Z]{2,}$";

    public boolean validateGivenDomain(String domain) {
        if (domain.matches(REGEX)) {
            return true;
        }
        else {
            logger.error(String.format("Could not validate domain '%s'", domain));
            return false;
        }
    }
}
