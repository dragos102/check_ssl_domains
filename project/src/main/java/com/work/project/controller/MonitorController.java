package com.work.project.controller;

import com.work.project.service.MonitorConcurrentFileService;
import com.work.project.service.MonitorService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

@RestController
public class MonitorController {

    @Autowired
    private MonitorService monitorService;

    /**
     * This method will print some information about a given domain
     * @param domain the name of the domain
     * @return Domain, Issuer, Subject and Expiry date of the given domain
     */
    @GetMapping(value = "/api/domainInformation", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, String> getDomainInformation(@RequestParam("domain") String domain) {
        return monitorService.getDomainInformation(domain);
    }

    /**
     * This method will determinate the number of days until the SSL certificate will expiry for a given list of domains
     * @param domains - the list of domains
     * @return a Map with the key - domain and the value - number of days until that certificate will expire
     * will return -1 as value if the domain is not correct
     */
    @PostMapping(value= "/api/domainsCertificateExpiry", produces = MediaType.APPLICATION_JSON_VALUE,
            consumes = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Integer> getDomainsCertificateExpiry(@RequestBody List<String> domains){
        return monitorService.getDomainsCertificatesExpiry(domains);
    }

    /**
     * Retrieves the domains that will expiry in the next search days
     *
     * @param days the number of upcoming days used as the threshold to filter expiry dates
     * @return the domains that will expiry in the next search days
     */
    @GetMapping(value="/api/domainsExpiry", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Long> getDomainsExpiryInTheNextGivenDays(@RequestParam("days") Integer days){
        return monitorService.getDomainsExpiryInTheNextGivenDays(days);
    }

    /**
     * Provides the historical records of a domain
     *
     * @param domain the domain name for which history is being requested
     * @return a map with dates as keys and their corresponding values related to the certificates expiry dates from history
     */
    @GetMapping(value="/api/domainHistory", produces = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, LocalDate> getHistoryForAGivenDomain(@RequestParam("domain") String domain){
        return monitorService.getHistoryForAGivenDomain(domain);
    }

    /**
     * Processes a bulk upload of domains via a multipart file.
     * <p>
     * Reads the file content, processes each domain (with multi-threading),
     * and returns a mapping of domain names to their days until expiry.
     *
     * @param file the multipart file containing domain entries (one per line)
     * @return a map where each domain is associated with an integer representing days until expiry
     * @throws Exception if an error occurs during file processing or SSL checking
     */
    @PostMapping(value="/api/bulkUpload", produces = MediaType.APPLICATION_JSON_VALUE, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Integer> bulkUpload(@RequestParam("file") MultipartFile file) throws Exception {
        return this.processFile(file);
    }

    /**
     * Handles concurrent processing of the uploaded file.
     * <p>
     * Splits the file content into chunks and assigns each chunk to a thread for domain expiry checking.
     *
     * @param file the uploaded MultipartFile containing domain entries
     * @return a concurrent map of domain names to their expiry in days
     * @throws Exception if any thread fails or interruptions occur during processing
     */
    private Map<String, Integer> processFile(MultipartFile file) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(10);
        Map<String, Integer> domainExpiryMap = new ConcurrentHashMap<>();

        long chunkSize = file.getSize() / 10;
        for (int i = 0; i < 10; i++) {
            long start = i * chunkSize;
            long end = (i == 9) ? file.getSize() : (i + 1) * chunkSize;
            executor.submit(new MonitorConcurrentFileService(file, start, end, domainExpiryMap));
        }

        executor.shutdown();
        executor.awaitTermination(Long.MAX_VALUE, TimeUnit.SECONDS);

        return domainExpiryMap;
    }
}
