from app.models import ErrorDetail


class ServiceError(Exception):
    def __init__(self, status: int, code: str, message: str, retryable: bool = False):
        super().__init__(code)
        self.status = status
        self.detail = ErrorDetail(code=code, message=message, retryable=retryable)


def upstream_failure() -> ServiceError:
    return ServiceError(502, "upstream_error", "模型服务响应失败，请稍后重试。", True)
