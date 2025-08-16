package com.work.project.repository;

import com.work.project.model.MonitorModel;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;


@Repository
public interface MonitorRepository extends JpaRepository<MonitorModel, Integer> {
    List<MonitorModel> findByDateBefore(LocalDate dateBefore);

    List<MonitorModel> findByDomainName(String domain);
}
