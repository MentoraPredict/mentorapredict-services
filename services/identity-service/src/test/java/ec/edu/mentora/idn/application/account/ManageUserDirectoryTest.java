package ec.edu.mentora.idn.application.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ec.edu.mentora.idn.application.port.in.account.UserDirectoryUseCase.ProfileRequest;
import ec.edu.mentora.idn.application.port.in.account.UserDirectoryUseCase.UpdateResult;
import ec.edu.mentora.idn.application.port.out.account.UserDirectoryStorePort;
import ec.edu.mentora.idn.domain.access.ProviderKind;
import ec.edu.mentora.idn.domain.account.DirectoryUser;
import ec.edu.mentora.idn.domain.account.DirectoryUser.Profile;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The users of an institution and the changes to their profile. */
class ManageUserDirectoryTest {
  private static final String PHOTO = "https://photos.example.test/a.png";

  private final UUID institution = UUID.randomUUID();
  private final UUID userId = UUID.randomUUID();
  private final UUID author = UUID.randomUUID();
  private final UserDirectoryStorePort users = mock(UserDirectoryStorePort.class);
  private final ManageUserDirectory directory = new ManageUserDirectory(users);
  private final DirectoryUser stored =
      new DirectoryUser(
          userId,
          "mjperez",
          new Profile("Maria", "Jose", "Perez", PHOTO),
          ProviderKind.LOCAL,
          true,
          List.of("DOC"));

  @BeforeEach
  void exists() {
    when(users.find(institution, userId)).thenReturn(Optional.of(stored));
    when(users.findAll(institution)).thenReturn(List.of(stored));
  }

  private UpdateResult update(String first, String second, String surname, String picture) {
    return directory.update(
        institution, userId, new ProfileRequest(first, second, surname, picture), author);
  }

  @Test
  void listsAndFindsTheUsersOfTheStore() {
    assertThat(directory.list(institution)).containsExactly(stored);
    assertThat(directory.find(institution, userId)).contains(stored);
  }

  @Test
  void savesTheNewProfileWithTheFieldsThatChanged() {
    UpdateResult result = update("Ana", null, "Lopez", "");

    assertThat(result.status()).isEqualTo(UpdateResult.Status.UPDATED);
    assertThat(result.user().profile()).isEqualTo(new Profile("Ana", null, "Lopez", null));
    assertThat(result.user().username()).isEqualTo("mjperez");
    verify(users)
        .save(eq(institution), eq(userId), eq(new Profile("Ana", null, "Lopez", null)), any());
  }

  @Test
  void aProfileWithoutChangesIsNotWritten() {
    UpdateResult result = update("Maria", "Jose", "Perez", null);

    assertThat(result.status()).isEqualTo(UpdateResult.Status.UPDATED);
    assertThat(result.user()).isEqualTo(stored);
    verify(users, never()).save(any(), any(), any(), any());
  }

  @Test
  void anInvalidNameOrPhotoAndAnUnknownUserAreReported() {
    assertThat(update("123", null, "Perez", null).status()).isEqualTo(UpdateResult.Status.INVALID);
    assertThat(update("Ana", null, "Perez", "http://insecure.example.test/a.png").status())
        .isEqualTo(UpdateResult.Status.INVALID);
    when(users.find(institution, userId)).thenReturn(Optional.empty());

    assertThat(update("Ana", null, "Perez", null).status())
        .isEqualTo(UpdateResult.Status.USER_NOT_FOUND);
    verify(users, never()).save(any(), any(), any(), any());
  }
}
