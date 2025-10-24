import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:photo_analyzer/src/gender_detector.dart';
import 'package:photo_analyzer/src/photo_analyzer_platform_interface.dart';

class MethodChannelPhotoAnalyzer extends PhotoAnalyzerPlatform {
  @visibleForTesting
  final methodChannel = const MethodChannel('photo_analyzer');
  GenderDetector? genderDetector;
  @override
  Future<List<Object?>> detectFaces({required Uint8List image}) async {
    final faces = await methodChannel
        .invokeMethod<List<Object?>>('detectFaces', {"image": image});
    return faces!;
  }

  @override
  Future<String> genderPrediction({required Uint8List image}) async {
    String gender = 'male';
    await detectFaces(image: image).then((value) async {
      if (value.isNotEmpty) {
        if (genderDetector == null) {
          return gender;
        }
        GenderResult? result = await genderDetector!
            .detectGenderFromBytes(value.first as Uint8List);
        if (result != null) {
          gender = result.gender.name;
        }
      }
    });
    return gender;
  }

  @override
  initilizeModel({required double threshold}) async {
    genderDetector = await GenderDetector.load();
  }
}
