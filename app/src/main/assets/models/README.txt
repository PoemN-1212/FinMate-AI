FinMate AI — Fast-Path Edge NLP Models Directory
================================================

After running `ml/finmate_kd_train.ipynb` on Kaggle (GPU T4 free), download
and place the following two exported files into this folder:

  1. finmate_textcnn.tflite  (~2.5 - 3.5 MB, distilled TextCNN Student)
  2. vocab.json              (word2idx + intent_labels + category_labels)

When both files are present and you rebuild the app, `HybridNlpEngine`
automatically switches from Keyword Fallback to LiteRT/TFLite inference (< 10 ms).
