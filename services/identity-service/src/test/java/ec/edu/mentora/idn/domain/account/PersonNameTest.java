package ec.edu.mentora.idn.domain.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class PersonNameTest {

  @ParameterizedTest
  @CsvSource({
    "María, José, Pérez, mjperez",
    "Carlos, , Vega, cvega",
    "Íñigo, '  ', Núñez, inunez",
    "Ana, Lucía, De la Torre, aldelatorre",
    "JUAN, , O'Brien-Smith, jobriensmith"
  })
  void buildsTheUserNameFromTheInitialsAndTheSurname(
      String first, String second, String surname, String username) {
    assertThat(new PersonName(first, second, surname).username(Set.of())).isEqualTo(username);
  }

  @Test
  void addsANumberOnlyWhenTheUserNameIsTaken() {
    PersonName name = new PersonName("María", "José", "Pérez");

    assertThat(name.username(Set.of("mjperez"))).isEqualTo("mjperez1");
    assertThat(name.username(Set.of("mjperez", "mjperez1", "mjperezalta"))).isEqualTo("mjperez2");
    assertThat(name.username(Set.of("mjperezalta"))).isEqualTo("mjperez");
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "   ", "P3rez", "Søren", "---", "<b>"})
  void refusesANameAUserNameCannotBeWrittenWith(String surname) {
    assertThatThrownBy(() -> new PersonName("Ana", null, surname))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void refusesANameThatIsTooLong() {
    String long61 = "a".repeat(PersonName.MAX_LENGTH + 1);

    assertThatThrownBy(() -> new PersonName(long61, null, "Vega"))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
