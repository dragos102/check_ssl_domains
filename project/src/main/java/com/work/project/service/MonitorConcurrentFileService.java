package com.work.project.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.multipart.MultipartFile;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLPeerUnverifiedException;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URL;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.Map;

public class MonitorConcurrentFileService implements Runnable {
    private final Logger logger = LoggerFactory.getLogger(MonitorConcurrentFileService.class);
    private static final String PROTOCOL = "https://";


    private final MultipartFile file;
    private final long start;
    private final long end;
    private final Map<String, Integer> domainExpiryMap;

    public MonitorConcurrentFileService(MultipartFile file, long start, long end, Map<String, Integer> domainExpiryMap) {
        this.file = file;
        this.domainExpiryMap = domainExpiryMap;
        this.start = start;
        this.end = end;
    }

    /**
     * Entry point for the thread execution.
     * <p>
     * Reads a portion of the uploaded file (from `start` to `end` offsets), splits it into domain names,
     * and computes the number of days until each domain’s SSL certificate expires. Results are stored
     * in a concurrent map (`domainExpiryMap`).
     * <p>
     * All checked exceptions are caught and logged to prevent unexpected thread termination.
     */
    @Override
    public void run() {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(file.getInputStream()))) {
            reader.skip(start);
            char[] buffer = new char[(int) (end - start)];
            reader.read(buffer);
            String content = new String(buffer);
            String[] domains = content.split("\n");

            for (String domain : domains) {
                domain = domain.trim();
                if (!domain.isEmpty()) {
                    int daysUntilExpiry = getDomainExpiryDate(domain);
                    domainExpiryMap.put(domain, daysUntilExpiry);
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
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
}
