
import { useState } from "react";

export interface DataTableColumn<T> {
  key: keyof T;
  header: string;
  sortable?: boolean;
}

export interface SortConfig<T> {
  key: keyof T;
  direction: "asc" | "desc";
}

interface UseDataTableProps<T> {
  rows: T[];
  columns: DataTableColumn<T>[];
  selectedIds?: (string | number)[];
  onSelect?: (id: string | number, isSelected: boolean) => void;
  initialSort?: SortConfig<T>;
}

function useDataTable<T extends { id: string | number }>({
  rows,
  columns,
  selectedIds = [],
  onSelect,
  initialSort,
}: UseDataTableProps<T>) {
  const [sortConfig, setSortConfig] = useState<SortConfig<T> | null>(
    initialSort || null
  );

  function handleSort(key: keyof T) {
    const column = columns.find((column) => column.key === key);

    if (!column || !column.sortable) return;

    setSortConfig((previous) => {
      if (previous?.key === key) {
        return {
          key,
          direction: previous.direction === "asc" ? "desc" : "asc",
        };
      }

      return { key, direction: "asc" };
    });
  }

  const sortedRows = [...rows].sort((a, b) => {
    if (!sortConfig) return 0;

    const valueA = a[sortConfig.key];
    const valueB = b[sortConfig.key];

    if (valueA == null || valueB == null) return 0;

    let comparison = 0;

    if (typeof valueA === "number" && typeof valueB === "number") {
      comparison = valueA - valueB;
    } else {
      comparison = String(valueA).localeCompare(String(valueB));
    }

    return sortConfig.direction === "asc"
      ? comparison
      : -comparison;
  });

  function isSelected(id: string | number) {
    return selectedIds.includes(id);
  }

  function handleSelect(id: string | number, checked: boolean) {
    onSelect?.(id, checked);
  }

  return {
    sortedRows,
    sortConfig,
    handleSort,
    isSelected,
    handleSelect,
  };
}

export default useDataTable;
