from graphlib import TopologicalSorter, CycleError
from harness.domain.task import Task, TaskStatus


class TaskDependencyPolicy:
    def ensure_valid(self, tasks: list[Task]):
        task_map = {task.id: task for task in tasks}
        graph = TopologicalSorter()
        for task in tasks:
            for dependency_id in task.dependencies:
                dependency = self._validate_dependency(task, dependency_id, task_map)

            graph.add(task.id, *task.dependencies)

        self._ensure_acyclic(graph)

    def ensure_executable(self, task: Task, tasks: list[Task]):
        task_map = {task.id: task for task in tasks}
        for dependency_id in task.dependencies:
            dependency = self._validate_dependency(task, dependency_id, task_map)

            self._ensure_completed(dependency)


    # 불변식========================================================
    def _validate_dependency(self, task, dependency_id, task_map):
        dependency = task_map.get(dependency_id)

        if dependency is None:
            raise ValueError("존재하지 않는 선행 Task입니다.")

        if dependency.session_id != task.session_id:
            raise ValueError("다른 Session의 Task를 참조할 수 없습니다.")

        return dependency

    def _ensure_acyclic(self, graph):
        try:
            graph.prepare()
        except CycleError as e:
            raise ValueError("순환 의존 관계가 존재합니다.") from e

    def _ensure_completed(self, dependency):
        if dependency.status != TaskStatus.COMPLETED:
            raise ValueError("완료되지 않은 선행 Task가 존재합니다.")
