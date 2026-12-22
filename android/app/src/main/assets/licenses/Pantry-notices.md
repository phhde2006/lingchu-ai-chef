# 灵厨识材图片与字体

应用包中的 `pantry.tsv` 记录中文名、分类、图片 ID、别名、拼音索引和来源。对应图片位于 `assets/pantry/<ID>.webp`。这些图用于展示与选取食材。不同产地、切法和包装的外观可能不同。

## Ingredient Atlas

来源分类为英文小写的条目取自 [ionicam / Ingredient Atlas](https://huggingface.co/datasets/ionicam/ingredient-atlas/tree/e09a931655591427bd963ea03876ab82a94db7c9)，属于公开的 AI 生成图片。原图路径为 `images/webp/512/<来源分类>/<ID>.webp`。挑选、裁切、处理透明通道后压缩为 WebP。许可为 [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/)，随附原始说明见 [Ingredient-Atlas.md](Ingredient-Atlas.md)。

## Wikimedia Commons

下列实拍照片均经过缩放、裁切、透明边缘处理和 WebP 转码。各图片的原许可独立适用。

| 图片 ID | 作品与作者 | 许可 |
| --- | --- | --- |
| `bai-zhi` | [Dried angelica dahurica slices](https://commons.wikimedia.org/wiki/File:Dried_angelica_dahurica_slices.jpg)，Fumikas Sagisavas | [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/) |
| `qinghua` | [Green peppercorns (1)](https://commons.wikimedia.org/wiki/File:Green_peppercorns_(1).jpg)，Fumikas Sagisavas | [CC0 1.0](https://creativecommons.org/publicdomain/zero/1.0/) |
| `sweet-bean-sauce` | [Sweetnoodlesauce](https://commons.wikimedia.org/wiki/File:Sweetnoodlesauce.jpg)，SunnyPie (Flickr) | [CC BY 2.0](https://creativecommons.org/licenses/by/2.0/) |

## 灵厨补充图片

来源标记为「灵厨」的食材和首页番茄土豆主图为项目补充的写实风格生成图。没有使用家庭相册或用户上传的识别照片。

其中以 `lc800-` 开头的 440 张食材图由项目方提供，编号与《灵厨-800常见食材清单》的原序号对应。随应用提供的是带透明通道的 240 × 240 WebP 缩略图。上方第三方图库的许可仅适用于各自来源的图片。

## 字体

`pantry_display` 和 `pantry_text` 是 [Noto Serif SC](https://github.com/google/fonts/tree/main/ofl/notoserifsc) 的重命名字形子集。字重分别为 710 和 555，许可见 [NotoSerifSC-OFL.txt](NotoSerifSC-OFL.txt)。
