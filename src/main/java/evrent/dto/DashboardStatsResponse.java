package evrent.dto;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DashboardStatsResponse {
    private long totalUsers;
    private long totalOwners;
    private long totalRentals;
    private long totalRevenue;
    
    // So sánh với tháng trước
    private long prevMonthUsers;
    private long prevMonthOwners;
    private long prevMonthRentals;
    private long prevMonthRevenue;
    
    private double usersGrowthPercent;
    private double ownersGrowthPercent;
    private double rentalsGrowthPercent;
    private double revenueGrowthPercent;
    
    private int month;
    private int year;
}
