package kr.pknu.s202112165.leekangmin;

import android.location.Location;
import com.google.android.gms.maps.model.LatLng;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class RouteOptimizer {

    // 계산된 최단 거리 결과를 저장할 변수
    private double minTotalDistance = Double.MAX_VALUE;
    // 최적의 경로(목적지 순서)를 저장할 리스트
    private List<LatLng> bestPermutation = null;

    // TSP 알고리즘(브루트 포스)을 실행하여 최적 경로를 반환하는 메서드

    public List<LatLng> solveTSP(LatLng start, List<LatLng> destinations) {
        // 초기화
        bestPermutation = new ArrayList<>();
        minTotalDistance = Double.MAX_VALUE;

        // 순열 탐색 시작 (출발지는 고정하고 목적지들만 섞음)
        permute(new ArrayList<>(destinations), 0, start);

        // 결과 생성: 출발지 -> 최적화된 목적지 순서
        List<LatLng> finalRoute = new ArrayList<>();
        finalRoute.add(start);
        if (bestPermutation != null) {
            finalRoute.addAll(bestPermutation);
        }
        return finalRoute;
    }
    // 계산된 최단 거리를 반환 (단위: km)

    public double getMinDistanceInKm() {
        return minTotalDistance / 1000.0;
    }

    // 재귀적으로 순열을 생성하여 모든 경우의 수를 확인
    private void permute(List<LatLng> arr, int k, LatLng startNode) {
        // 모든 목적지의 순서가 결정되었을 때
        if (k == arr.size()) {
            // 현재 경로 구성: Start -> arr[0] -> arr[1] ...
            List<LatLng> currentRoute = new ArrayList<>();
            currentRoute.add(startNode);
            currentRoute.addAll(arr);

            // 거리 계산
            double currentDist = calculateTotalDistance(currentRoute);

            // 최소 거리 갱신
            if (currentDist < minTotalDistance) {
                minTotalDistance = currentDist;
                bestPermutation = new ArrayList<>(arr); // 깊은 복사
            }
        } else {
            for (int i = k; i < arr.size(); i++) {
                Collections.swap(arr, i, k);
                permute(arr, k + 1, startNode);
                Collections.swap(arr, i, k); // 백트래킹 (원상복구)
            }
        }
    }

    // 경로 리스트의 전체 총 거리를 계산
    private double calculateTotalDistance(List<LatLng> route) {
        double totalDist = 0;
        for (int i = 0; i < route.size() - 1; i++) {
            totalDist += getDistanceBetween(route.get(i), route.get(i + 1));
        }
        return totalDist;
    }

    // 두 좌표 사이의 거리를 미터 단위로 반환
    private double getDistanceBetween(LatLng p1, LatLng p2) {
        float[] results = new float[1];
        Location.distanceBetween(p1.latitude, p1.longitude, p2.latitude, p2.longitude, results);
        return results[0];
    }
}
