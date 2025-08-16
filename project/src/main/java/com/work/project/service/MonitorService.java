package com.work.project.service;

import com.work.project.exception.MonitorException;
import com.work.project.model.MonitorModel;
import com.work.project.repository.MonitorRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLPeerUnverifiedException;
import java.net.URL;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MonitorService {

    private final Logger logger = LoggerFactory.getLogger(MonitorService.class);

    private static final String PROTOCOL = "https://";

    @Autowired
    private MonitorValidatorService monitorValidatorService;
    @Autowired
    private MonitorRepository monitorRepository;

    /**
     * Retrieves key SSL certificate information for the specified domain.
     *
     * <p>Establishes an HTTPS connection to the domain, retrieves the first X509 certificate,
     * and returns a map containing:
     * <ul>
     *   <li><em>Domain</em>: the domain name</li>
     *   <li><em>Issuer</em>: the certificate issuer's principal</li>
     *   <li><em>Subject</em>: the certificate subject's principal</li>
     *   <li><em>Expiry Date</em>: the certificate's expiration date</li>
     * </ul>
     *
     * @param domain the domain name (e.g., "example.com"); must be valid according to {@code MonitorValidatorService}
     * @return a map of certificate attributes for the domain; empty if information cannot be determined
     */
    public Map<String, String> getDomainInformation(String domain) {
        Map<String, String> domainInformation = new HashMap<>();

        monitorValidatorService.validateGivenDomain(domain);
        try {
            URL url = new URL(PROTOCOL + domain);
            HttpsURLConnection conn = (HttpsURLConnection) url.openConnection();
            conn.connect();

            Certificate[] certs = conn.getServerCertificates();

            for (Certificate cert : certs) {
                if (cert instanceof X509Certificate x509Cert) {
                    domainInformation.put("Domain", domain);
                    domainInformation.put("Issuer", String.valueOf(x509Cert.getIssuerX500Principal()));
                    domainInformation.put("Subject", String.valueOf(x509Cert.getSubjectX500Principal()));
                    domainInformation.put("Expiry Date", String.valueOf(x509Cert.getNotAfter()));
                    // SSL certificate is the first one that s why we have to stop iterating
                    break;
                }
            }
        } catch (SSLPeerUnverifiedException e) {
            logger.error(String.format("Could not verify SSL peer for domain: %s ", domain));
        } catch (Exception e) {
            logger.error(String.format("Error checking domain %s : %s", domain, e.getMessage()));
        }
        return domainInformation;
    }


    /**
     * Determines the number of days until SSL certificate expiry for each valid domain in the provided list.
     *
     * <p>Filters the input list for domains deemed valid using {@code MonitorValidatorService}, then computes the days
     * until expiry of each domain's SSL certificate.
     *
     * @param domains list of domain names to check
     * @return a map where each key is a valid domain name and its value is the number of days until expiry;
     *         domains deemed invalid are excluded
     */
    public Map<String, Integer> getDomainsCertificatesExpiry(List<String> domains) {
        return domains
                .stream()
                .filter(domain -> monitorValidatorService.validateGivenDomain(domain))
                .collect(Collectors.toMap(
                        domain -> domain,
                        this::getDomainExpiryDate
                ));
    }

    /**
     * Logs and persists SSL certificate expiry dates for valid domains from the input list.
     *
     * <p>For each domain:
     * <ul>
     *   <li>Validates domain using {@code MonitorValidatorService}</li>
     *   <li>Logs number of days until expiry</li>
     *   <li>Persists the domain and its computed future expiry date in the database via {@code MonitorModel}</li>
     * </ul>
     * Invalid domains are logged and skipped.
     */
    public void determinateCertificatesExpiry(List<String> domains) {
        for (String domain : domains) {
            if (monitorValidatorService.validateGivenDomain(domain)) {
                var expiryDate = getDomainExpiryDate(domain);
                logger.info(String.format("Save in the database the domain: %s, having %d days left for expiry", domain, expiryDate));
                monitorRepository.save(MonitorModel.builder().domainName(domain).date(LocalDate.now().plusDays(expiryDate)).build());
            } else {
                logger.info(String.format("Could not save in the database the domain: %s because is not valid", domain));
            }

        }
    }

    /**
     * Calculates the remaining days until the SSL certificate of the specified domain expires.
     * <p>
     * Uses HTTPS connection to retrieve the domain's SSL certificates, extracts the first X509
     * certificate, and computes a day-based difference between its expiration date (`NotAfter`) and
     * the current system time.
     * <p>
     * Returns -1 if the certificate cannot be verified or any error occurs during the check.
     *
     * @param domain the domain name to inspect (e.g., "example.com")
     * @return the number of whole days until the certificate expires, or -1 if unavailable
     */
    private Integer getDomainExpiryDate(String domain) {
        try {
            URL url = new URL(PROTOCOL + domain);
            HttpsURLConnection conn = (HttpsURLConnection) url.openConnection();
            conn.connect();

            Certificate[] certs = conn.getServerCertificates();

            for (Certificate cert : certs) {
                if (cert instanceof X509Certificate x509Cert) {
                    long millisUntilExpiry = x509Cert.getNotAfter().getTime() - System.currentTimeMillis();
                    long daysUntilExpiry = millisUntilExpiry / (1000 * 60 * 60 * 24);
                    return Math.toIntExact(daysUntilExpiry);
                }
            }
        } catch (SSLPeerUnverifiedException e) {
            logger.error(String.format("Could not verify SSL peer for domain: %s ", domain));
        } catch (Exception e) {
            logger.error(String.format("Error checking domain %s : %s", domain, e.getMessage()));
        }
        // will return -1 to show that we cannot determinate the value of number of days until expiring
        // the value has to me higher or equal to 0
        return -1;
    }

    /**
     * This method queries the repository for all monitor entries whose date lies before
     * the current date plus the given threshold, then calculates the day difference for each.
     *
     * @param days  the number of upcoming days to use as the upper threshold for expiry
     * @return a map where each key is a domain name and the value is the number of days
     *         remaining until expiry.
     *         Returns an empty map if no domains match the criteria.
     */
    public Map<String, Long> getDomainsExpiryInTheNextGivenDays(Integer days) {
        return monitorRepository.findByDateBefore(LocalDate.now().plusDays(days)).stream().collect(Collectors.toMap(
                monitor -> monitor.getDomainName(),
                monitor -> ChronoUnit.DAYS.between(LocalDate.now(), monitor.getDate())
        ));
    }

    /**
     * Validates that the domain is considered valid according to the
     * {@code MonitorValidatorService}. If validation fails, a {@code MonitorException}
     * is thrown. If successful, returns a mapping of the domain to each recorded monitoring date.
     *
     * @param domain  the domain name for which history is requested; must be a valid domain.
     * @return a map where keys are the domain (repeated) and values are the associated monitoring dates.
     */
    public Map<String, LocalDate> getHistoryForAGivenDomain(String domain) {
        if(!monitorValidatorService.validateGivenDomain(domain)) {
            throw new MonitorException(String.format("Invalid domain: %s", domain));
        }
        return monitorRepository.findByDomainName(domain).stream().collect(Collectors.toMap(MonitorModel::getDomainName, MonitorModel::getDate));
    }
}
