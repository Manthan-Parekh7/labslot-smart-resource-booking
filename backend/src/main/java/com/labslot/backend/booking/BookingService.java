package com.labslot.backend.booking;

import com.labslot.backend.resource.Resource;
import com.labslot.backend.resource.ResourceNotActiveException;
import com.labslot.backend.resource.ResourceNotFoundException;
import com.labslot.backend.resource.ResourceRepository;
import com.labslot.backend.resource.ResourceStatus;
import com.labslot.backend.user.User;
import com.labslot.backend.user.UserNotFoundException;
import com.labslot.backend.user.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for concurrency-safe {@link Booking} creation, queries, and cancellation.
 */
@Service
public class BookingService {

    static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("id", "createdAt", "startTime", "endTime", "status");

    private final BookingRepository bookingRepository;
    private final UserRepository userRepository;
    private final ResourceRepository resourceRepository;
    private final Clock clock;

    public BookingService(
            BookingRepository bookingRepository,
            UserRepository userRepository,
            ResourceRepository resourceRepository,
            Clock clock
    ) {
        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
        this.resourceRepository = resourceRepository;
        this.clock = clock;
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
            throw new ResourceNotActiveException(resourceId, resource.getStatus());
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

    @Transactional(readOnly = true)
    public BookingPageResponse listBookingsForUser(Long userId, int page, int size, Sort sort) {
        if (userId == null) {
            throw new IllegalArgumentException("User id must not be null");
        }
        Pageable pageable = buildValidatedPageable(page, size, sort);
        Page<Booking> bookings = bookingRepository.findByUserId(userId, pageable);
        return BookingPageResponse.from(bookings);
    }

    @Transactional(readOnly = true)
    public BookingPageResponse listAllBookings(int page, int size, Sort sort) {
        Pageable pageable = buildValidatedPageable(page, size, sort);
        Page<Booking> bookings = bookingRepository.findAll(pageable);
        return BookingPageResponse.from(bookings);
    }

    @Transactional(readOnly = true)
    public BookingResponse getBookingById(Long bookingId, Long requesterUserId, boolean isAdmin) {
        validateBookingId(bookingId);
        Booking booking = bookingRepository.findDetailedById(bookingId)
                .orElseThrow(() -> new BookingNotFoundException(bookingId));
        enforceOwnershipOrAdmin(booking, requesterUserId, isAdmin, "access");
        return BookingResponse.from(booking);
    }

    @Transactional
    public BookingResponse cancelBooking(Long bookingId, Long requesterUserId, boolean isAdmin) {
        validateBookingId(bookingId);
        // Lock the booking row to prevent conflicting concurrent cancellations.
        Booking booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new BookingNotFoundException(bookingId));
        enforceOwnershipOrAdmin(booking, requesterUserId, isAdmin, "cancel");
        booking.cancel(Instant.now(clock));
        return BookingResponse.from(booking);
    }

    private void enforceOwnershipOrAdmin(
            Booking booking,
            Long requesterUserId,
            boolean isAdmin,
            String action
    ) {
        if (!isAdmin && !booking.getUser().getId().equals(requesterUserId)) {
            throw new AccessDeniedException("Not authorized to " + action + " this booking");
        }
    }

    private Pageable buildValidatedPageable(int page, int size, Sort sort) {
        if (page < 0) {
            throw new IllegalArgumentException("page must be greater than or equal to 0");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("size must be between 1 and " + MAX_PAGE_SIZE);
        }
        Sort effectiveSort = (sort == null || sort.isUnsorted())
                ? Sort.by(Sort.Direction.DESC, "createdAt")
                : sort;
        for (Sort.Order order : effectiveSort) {
            if (!ALLOWED_SORT_FIELDS.contains(order.getProperty())) {
                throw new IllegalArgumentException("Unsupported sort field: " + order.getProperty());
            }
        }
        return PageRequest.of(page, size, effectiveSort);
    }

    private void validateBookingId(Long bookingId) {
        if (bookingId == null || bookingId <= 0) {
            throw new IllegalArgumentException("Booking id must be positive");
        }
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
