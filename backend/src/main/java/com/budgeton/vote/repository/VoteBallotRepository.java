package com.budgeton.vote.repository;

import com.budgeton.vote.entity.VoteBallot;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VoteBallotRepository extends JpaRepository<VoteBallot, Long> {

}
