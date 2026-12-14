package ar.edu.austral.grupo10.snippet.repository;

import ar.edu.austral.grupo10.snippet.model.UserRules;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRulesRepository extends JpaRepository<UserRules, UserRules.Id> {}
