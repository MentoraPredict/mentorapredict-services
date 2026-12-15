package ec.edu.mentora.peo.application.port.out;

/** ACA boundary: transport-free candidate types; authorization remains an external agreement. */
public interface AcademiaPort {
  enum PeriodState {
    PERIOD_STATE_UNSPECIFIED,
    PERIOD_STATE_PLANNED,
    PERIOD_STATE_ACTIVE,
    PERIOD_STATE_CLOSED,
    PERIOD_STATE_CANCELLED
  }

  enum LevelState {
    LEVEL_STATE_UNSPECIFIED,
    LEVEL_STATE_ACTIVE,
    LEVEL_STATE_INACTIVE
  }

  enum CourseState {
    COURSE_STATE_UNSPECIFIED,
    COURSE_STATE_ACTIVE,
    COURSE_STATE_INACTIVE
  }

  enum GroupState {
    GROUP_STATE_UNSPECIFIED,
    GROUP_STATE_PLANNED,
    GROUP_STATE_OPEN,
    GROUP_STATE_CLOSED
  }

  record Period(
      String id,
      String code,
      String name,
      String startDate,
      String endDate,
      PeriodState state,
      long version) {}

  record CreatePeriodRequest(String code, String name, String startDate, String endDate) {}

  record UpdatePeriodRequest(
      String id,
      String code,
      String name,
      String startDate,
      String endDate,
      java.util.Optional<Long> expectedVersion) {}

  record ActivatePeriodRequest(String id, java.util.Optional<Long> expectedVersion) {}

  record ClosePeriodRequest(String id, java.util.Optional<Long> expectedVersion) {}

  record CancelPeriodRequest(String id, java.util.Optional<Long> expectedVersion) {}

  record ListPeriodsRequest(int pageSize, String pageToken) {}

  record ListPeriodsResponse(java.util.List<Period> periods, String nextPageToken) {
    public ListPeriodsResponse {
      periods = java.util.List.copyOf(periods);
    }
  }

  record EducationLevel(String id, String code, String name, int order, LevelState state) {}

  record CreateLevelRequest(String code, String name, int order) {}

  record UpdateLevelRequest(String id, String code, String name, int order, LevelState state) {}

  record ListLevelsRequest(int pageSize, String pageToken) {}

  record ListLevelsResponse(java.util.List<EducationLevel> levels, String nextPageToken) {
    public ListLevelsResponse {
      levels = java.util.List.copyOf(levels);
    }
  }

  record Course(
      String id, String levelId, String code, String name, int order, CourseState state) {}

  record CreateCourseRequest(String levelId, String code, String name, int order) {}

  record UpdateCourseRequest(
      String id, String levelId, String code, String name, int order, CourseState state) {}

  record ListCoursesRequest(java.util.Optional<String> levelId, int pageSize, String pageToken) {}

  record ListCoursesResponse(java.util.List<Course> courses, String nextPageToken) {
    public ListCoursesResponse {
      courses = java.util.List.copyOf(courses);
    }
  }

  record Capacity(int total, int occupied) {}

  record Group(
      String id,
      String periodId,
      String courseId,
      String code,
      Capacity capacity,
      GroupState state,
      long version) {}

  record CreateGroupRequest(String periodId, String courseId, String code, int capacity) {}

  record ListGroupsRequest(java.util.Optional<String> periodId, int pageSize, String pageToken) {}

  record ListGroupsResponse(java.util.List<Group> groups, String nextPageToken) {
    public ListGroupsResponse {
      groups = java.util.List.copyOf(groups);
    }
  }

  record OpenGroupRequest(String id, java.util.Optional<Long> expectedVersion) {}

  record CloseGroupRequest(String id, java.util.Optional<Long> expectedVersion) {}

  record UpdateCapacityRequest(
      String groupId, int capacity, java.util.Optional<Long> expectedVersion) {}

  record AcademicStructure(
      java.util.List<Period> periods,
      java.util.List<EducationLevel> levels,
      java.util.List<Course> courses,
      java.util.List<Group> groups) {
    public AcademicStructure {
      periods = java.util.List.copyOf(periods);
      levels = java.util.List.copyOf(levels);
      courses = java.util.List.copyOf(courses);
      groups = java.util.List.copyOf(groups);
    }
  }

  Period createPeriod(CreatePeriodRequest request);

  Period getPeriod(String id);

  ListPeriodsResponse listPeriods(ListPeriodsRequest request);

  Period updatePeriod(UpdatePeriodRequest request);

  Period activatePeriod(ActivatePeriodRequest request);

  Period closePeriod(ClosePeriodRequest request);

  Period cancelPeriod(CancelPeriodRequest request);

  EducationLevel createLevel(CreateLevelRequest request);

  ListLevelsResponse listLevels(ListLevelsRequest request);

  EducationLevel updateLevel(UpdateLevelRequest request);

  Course createCourse(CreateCourseRequest request);

  Course getCourse(String id);

  ListCoursesResponse listCourses(ListCoursesRequest request);

  Course updateCourse(UpdateCourseRequest request);

  Group createGroup(CreateGroupRequest request);

  Group getGroup(String id);

  ListGroupsResponse listGroups(ListGroupsRequest request);

  Group openGroup(OpenGroupRequest request);

  Group closeGroup(CloseGroupRequest request);

  Group updateCapacity(UpdateCapacityRequest request);

  AcademicStructure getAcademicStructure();
}
