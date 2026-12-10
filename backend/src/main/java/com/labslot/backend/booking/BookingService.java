package com.labslot.backend.booking;

import com.labslot.backend.resource.Resource;
import com.labslot.backend.resource.ResourceNotFoundException;
import com.labslot.backend.resource.ResourceRepository;
import com.labslot.backend.resource.ResourceStatus;
import com.labslot.backend.user.User;
import com.labslot.backend.user.UserNotFoundException;
import com.labslot.backend.user.UserRepository;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for concurrency-safe {@link Booking} creation.
 */
@Service
public class BookingService {

    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final ResourceRepository resourceRepository;

    public BookingService(
            BookingRepository bookingRepository,
            UserRepository userRepository,
            ResourceRepository resourceRepository
    ) {
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
        this.resourceRepository = resourceRepository;
    }

    @Transactional
    public Booking createBooking(Long userId, Long resourceId, Instant startTime, Instant endTime) {
        validateInputs(userId, resourceId, startTime, endTime);

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserNotFoundException(userId));

        // Acquire a pessimistic write lock on the resource row before checking overlaps.
        Resource resource = resourceRepository.findByIdForUpdate(resourceId)
                .orElseThrow(() -> new ResourceNotFoundException(resourceId));

        if (resource.getStatus() != ResourceStatus.ACTIVE) {
            throw new IllegalStateException(
                    "Resource " + resourceId + " is not active for booking (status: " + resource.getStatus() + ")"
            );
        }

        if (bookingRepository.existsOverlappingConfirmedBooking(resourceId, startTime, endTime)) {
            throw new BookingConflictException(
                    "Resource " + resourceId + " already has a confirmed booking overlapping ["
                            + startTime + ", " + endTime + ")"
            );
        }

        Booking booking = new Booking(user, resource, startTime, endTime);
        return bookingRepository.save(booking);
    }

    private void validateInputs(Long userId, Long resourceId, Instant startTime, Instant endTime) {
        if (userId == null) {
            throw new IllegalArgumentException("User id must not be null");
        }
        if (resourceId == null) {
            throw new IllegalArgumentException("Resource id must not be null");
        }
        if (startTime == null || endTime == null) {
            throw new IllegalArgumentException("Booking startTime and endTime must not be null");
        }
        if (!startTime.isBefore(endTime)) {
            throw new IllegalArgumentException("Booking startTime must be before endTime");
        }
    }
}
