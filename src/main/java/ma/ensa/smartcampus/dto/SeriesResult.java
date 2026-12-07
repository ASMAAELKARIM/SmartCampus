package ma.ensa.smartcampus.dto;

import java.util.List;

/** Résultat d'une série : réservations créées et dates ignorées avec leur motif. */
public record SeriesResult(long serieId, List<ReservationDetails> reservees, List<SeriesOccurrence> ignorees) {}
