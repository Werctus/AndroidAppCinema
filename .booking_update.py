from pathlib import Path

root = Path("C:/Users/user/Desktop/CourseWork/SpringCourseWork")
base = root / "src/main/java/com/cinema"
updates = {}


def edit(file, old, new, count=1):
    path = base / file
    original = updates.get(path)
    if original is None:
        original = path.read_text(encoding="utf-8")
    assert original.count(old) == count, (file, original.count(old), old)
    updates[path] = original.replace(old, new)


def add(file, text):
    path = base / file
    assert not path.exists(), path
    updates[path] = text.lstrip()


add("dto/request/CancelBookedSeatsRequest.java", """
package com.cinema.dto.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.List;

public record CancelBookedSeatsRequest(@NotEmpty List<@NotNull @Positive Long> bookedSeatIds) {}
""")
edit("dto/response/BookingResponse.java", "    public static class SeatInfo {",
     """    public static class SeatInfo {
        private Long bookedSeatId;""")
edit("dto/response/BookingResponse.java", "        private LocalDateTime createdAt;",
     """        private LocalDateTime createdAt;
        private LocalDateTime admittedAt;""")
edit("controller/BookingController.java", "import com.cinema.dto.request.BookingRequest;",
     """import com.cinema.dto.request.BookingRequest;
import com.cinema.dto.request.CancelBookedSeatsRequest;""")
edit("controller/BookingController.java", "    // Отмена брони (только владелец или админ)",
     """    @PostMapping("/{id}/seats/cancel")
    public ResponseEntity<BookingResponse> cancelBookedSeats(
            @PathVariable Long id,
            @Valid @RequestBody CancelBookedSeatsRequest cancellation,
            HttpServletRequest request) {
        Long userId = jwtUtil.extractUserId(request.getHeader("Authorization").substring(7));
        return ResponseEntity.ok(bookingService.cancelBookedSeats(id, userId, cancellation.bookedSeatIds()));
    }

    // Отмена всей брони владельцем""")
edit("service/BookingService.java", "    void cancelBooking(Long bookingId, Long userId);",
     """    void cancelBooking(Long bookingId, Long userId);

    BookingResponse cancelBookedSeats(Long bookingId, Long userId, List<Long> bookedSeatIds);""")
edit("service/impl/BookingServiceImpl.java", "import org.springframework.stereotype.Service;",
     """import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;""")
edit("service/impl/BookingServiceImpl.java", "import java.util.List;",
     """import java.util.HashSet;
import java.util.List;
import java.util.Set;""")
file = "service/impl/BookingServiceImpl.java"
original = updates[base / file]
start = original.index("    @Override\n    @Transactional\n    public void cancelBooking(")
end = original.index("    @Override\n    public List<BookingResponse> getUserBookings", start)
notification = original[original.index("        try {", start):end].rstrip()
replacement = """    @Override
    @Transactional
    public void cancelBooking(Long bookingId, Long userId) {
        cancelEntireBooking(ownedActiveBookingForCancellation(bookingId, userId));
    }

    @Override
    @Transactional
    public BookingResponse cancelBookedSeats(Long bookingId, Long userId, List<Long> bookedSeatIds) {
        Booking booking = ownedActiveBookingForCancellation(bookingId, userId);
        Set<Long> requested = new HashSet<>(bookedSeatIds);
        List<BookedSeat> seats = booking.getBookedSeats();
        List<BookedSeat> cancelled = seats.stream().filter(seat -> requested.contains(seat.getId())).toList();
        if (requested.isEmpty() || cancelled.size() != requested.size()) {
            throw new BusinessLogicException("Выбранные места больше не входят в эту бронь");
        }

        if (cancelled.size() == seats.size()) {
            cancelEntireBooking(booking);
            return mapToResponse(booking);
        }

        BigDecimal previousPrice = sumSeatPrices(seats);
        BigDecimal oldDiscount = booking.getDiscountAmount();
        seats.removeIf(seat -> requested.contains(seat.getId()));
        BigDecimal remainingPrice = sumSeatPrices(seats);
        BigDecimal remainingDiscount = oldDiscount == null || previousPrice.signum() == 0
                ? BigDecimal.ZERO
                : oldDiscount.multiply(remainingPrice).divide(previousPrice, 2, RoundingMode.HALF_UP);
        booking.setDiscountAmount(remainingDiscount);
        booking.setTotalAmount(remainingPrice.subtract(remainingDiscount));
        return mapToResponse(bookingRepository.save(booking));
    }

    private BigDecimal sumSeatPrices(List<BookedSeat> seats) {
        return seats.stream().map(BookedSeat::getFixedPrice).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private Booking ownedActiveBookingForCancellation(Long bookingId, Long userId) {
        Booking booking = bookingRepository.lockById(bookingId)
                .orElseThrow(() -> new BusinessLogicException("Бронь не найдена"));
        if (!booking.getUser().getId().equals(userId)) {
            throw new AccessDeniedException("Отменить места может только владелец бронирования");
        }
        if (booking.getStatus() != BookingStatus.PENDING && booking.getStatus() != BookingStatus.CONFIRMED) {
            throw new BusinessLogicException("Бронь уже отменена или истекла");
        }
        ensureNotAdmitted(bookingId);
        return booking;
    }

    private void cancelEntireBooking(Booking booking) {
        booking.setStatus(BookingStatus.CANCELLED);
        bookingRepository.save(booking);

"""
updates[base / file] = original[:start] + replacement + notification + "\n\n" + original[end:]
edit(file, """        BigDecimal baseAmount = booking.getBookedSeats().stream()
                .map(BookedSeat::getFixedPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);""",
     "        BigDecimal baseAmount = sumSeatPrices(booking.getBookedSeats());")
edit(file, ".map(bs -> BookingResponse.SeatInfo.builder()",
     """.map(bs -> BookingResponse.SeatInfo.builder()
                                .bookedSeatId(bs.getId())""")
edit(file, "                .createdAt(ticket.getCreatedAt())",
     """                .createdAt(ticket.getCreatedAt())
                .admittedAt(ticket.getAdmittedAt())""")

for path, text in updates.items():
    path.write_text(text, encoding="utf-8", newline="\n")
    print(path.relative_to(root))
