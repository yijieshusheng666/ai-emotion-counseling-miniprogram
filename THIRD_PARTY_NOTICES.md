# 第三方资料说明

## GoEmotions

本项目的情绪细粒度标签体系参考：

- Demszky, D., Movshovitz-Attar, D., Ko, J., Cowen, A., Nemade, G., & Liang, P. (2020).
  **GoEmotions: A Dataset of Fine-Grained Emotions.** ACL 2020.
- 项目地址：<https://github.com/google-research/google-research/tree/master/goemotions>
- 论文：<https://arxiv.org/abs/2005.00547>

采用方式：

- 仅参考其 27 类情绪标签（admiration、amusement、anger、annoyance、approval、caring、
  confusion、curiosity、desire、disappointment、disapproval、disgust、embarrassment、
  excitement、fear、gratitude、grief、joy、love、nervousness、optimism、pride、realization、
  relief、remorse、sadness、surprise）及其“细粒度情绪”思路。
- 中文线索词由本项目自行整理，映射回需求文档要求的 5 类情绪；未复制 GoEmotions 的
  Reddit 评论文本或标注数据。
- GoEmotions 原始语料为英文 Reddit 评论，不适合直接作为中文心理咨询对话的分类模型；
  如需模型级中文识别，应另行标注中文咨询语料并训练/调用多语言模型。

许可：

- `google-research` 仓库代码采用 Apache License 2.0。
- 数据集本身的使用请以 Google 发布页面与仓库中的数据说明为准；本项目未分发数据集文件。
