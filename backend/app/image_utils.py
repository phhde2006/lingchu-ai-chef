import base64
from io import BytesIO

from PIL import Image, ImageOps, UnidentifiedImageError

from app.errors import ServiceError

MAX_UPLOAD_BYTES = 12 * 1024 * 1024
MAX_IMAGE_PIXELS = 25_000_000


def invalid_image() -> ServiceError:
    return ServiceError(400, "invalid_image", "图片无法读取，或超过 12 MiB / 2500 万像素限制。")


def image_to_data_url(data: bytes) -> str:
    if not data or len(data) > MAX_UPLOAD_BYTES:
        raise invalid_image()
    try:
        with Image.open(BytesIO(data)) as source:
            if source.width <= 0 or source.height <= 0 or source.width * source.height > MAX_IMAGE_PIXELS:
                raise invalid_image()
            source.verify()
        with Image.open(BytesIO(data)) as source:
            with ImageOps.exif_transpose(source) as oriented:
                with oriented.convert("RGB") as image, BytesIO() as output:
                    image.thumbnail((1280, 1280), Image.Resampling.LANCZOS)
                    image.save(output, format="JPEG", quality=82)
                    raw_jpeg = output.getvalue()
                    if not raw_jpeg:
                        raise invalid_image()
                    return "data:image/jpeg;base64," + base64.b64encode(raw_jpeg).decode("ascii")
    except (
        UnidentifiedImageError,
        Image.DecompressionBombError,
        OSError,
        ValueError,
        SyntaxError,
        OverflowError,
        TypeError,
        EOFError,
    ):
        pass
    raise invalid_image()
