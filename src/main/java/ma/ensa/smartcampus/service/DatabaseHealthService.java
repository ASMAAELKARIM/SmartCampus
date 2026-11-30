package ma.ensa.smartcampus.service;

import lombok.RequiredArgsConstructor;
import ma.ensa.smartcampus.repository.UserRepository;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;

@Service
@RequiredArgsConstructor
public class DatabaseHealthService {
    private final UserRepository users;

    public boolean isAvailable() {
        try {
            return users.ping() == 1;
        } catch (DataAccessException | TransactionException unavailable) {
            return false;
        }
    }
}
